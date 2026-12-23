package com.incidents.stats;

import com.incidents.incident.Incident;
import com.incidents.incident.IncidentRepository;
import com.incidents.incident.IncidentStatus;
import com.incidents.incident.Severity;
import com.incidents.stats.DashboardStats.Count;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Builds the dashboard numbers. One query fetches the few columns needed for every incident in the date range,
 * then the breakdowns are counted in Java (simple, and the same SQL works on MySQL and the H2 test database).
 */
@Service
public class StatsService {

    static final int MAX_RANGE_DAYS = 366;

    private final IncidentRepository incidentRepository;
    private final Clock clock;

    public StatsService(IncidentRepository incidentRepository, Clock clock) {
        this.incidentRepository = incidentRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public DashboardStats dashboard(LocalDate from, LocalDate to) {
        LocalDate end = to != null ? to : LocalDate.now(clock);
        LocalDate start = from != null ? from : end.minusDays(29);
        if (start.isAfter(end)) {
            LocalDate swap = start;
            start = end;
            end = swap;
        }
        if (start.isBefore(end.minusDays(MAX_RANGE_DAYS))) {
            start = end.minusDays(MAX_RANGE_DAYS);
        }

        List<Object[]> rows = incidentRepository.findStatsRows(start.atStartOfDay(), end.plusDays(1).atStartOfDay());

        List<Count> byHour = new ArrayList<>();
        long[] hours = new long[24];
        Map<LocalDate, Long> days = new LinkedHashMap<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            days.put(d, 0L);
        }
        for (Object[] row : rows) {
            LocalDateTime occurredAt = (LocalDateTime) row[0];
            hours[occurredAt.getHour()]++;
            days.merge(occurredAt.toLocalDate(), 1L, Long::sum);
        }
        for (int h = 0; h < 24; h++) {
            byHour.add(new Count("%02d:00".formatted(h), hours[h]));
        }
        List<Count> byDay = days.entrySet().stream().map(e -> new Count(e.getKey().toString(), e.getValue())).toList();

        return new DashboardStats(
                start, end, rows.size(),
                incidentRepository.count(openWork()),
                incidentRepository.count(awaitingSupervisor()),
                incidentRepository.count(awaitingAdmin()),
                countBy(rows, r -> (String) r[1]),
                countBy(rows, r -> (String) r[2]),
                inEnumOrder(rows, r -> ((Severity) r[3]).name(), Severity.values()),
                inEnumOrder(rows, r -> ((IncidentStatus) r[4]).name(), IncidentStatus.values()),
                byHour,
                byDay);
    }

    @Transactional(readOnly = true)
    public MyStats mine(String username) {
        Specification<Incident> mine = (root, q, cb) -> cb.equal(root.get("reportedBy").get("username"), username);
        Specification<Incident> reviewed = (root, q, cb) -> cb.isNotNull(root.get("reviewedAt"));
        Specification<Incident> assignedToMe = (root, q, cb) -> cb.equal(root.get("assignedTo").get("username"), username);
        Specification<Incident> myQueue = awaitingSupervisor()
                .and((root, q, cb) -> cb.equal(root.get("reportedBy").get("supervisor").get("username"), username));
        long submitted = incidentRepository.count(mine);
        long reviewedCount = incidentRepository.count(mine.and(reviewed));
        return new MyStats(submitted, submitted - reviewedCount, reviewedCount,
                incidentRepository.count(assignedToMe.and(openWork())),
                incidentRepository.count(myQueue));
    }

    private static Specification<Incident> openWork() {
        return (root, q, cb) -> root.get("status").in(IncidentStatus.OPEN, IncidentStatus.IN_PROGRESS);
    }

    private static Specification<Incident> awaitingSupervisor() {
        return (root, q, cb) -> cb.and(
                cb.isNull(root.get("reviewedAt")),
                cb.isTrue(root.<Boolean>get("requiresSupervisorReview")),
                cb.isNull(root.get("supervisorReviewedAt")));
    }

    private static Specification<Incident> awaitingAdmin() {
        return (root, q, cb) -> cb.and(
                cb.isNull(root.get("reviewedAt")),
                cb.or(cb.isFalse(root.<Boolean>get("requiresSupervisorReview")),
                        cb.isNotNull(root.get("supervisorReviewedAt"))));
    }

    /** Most common first. */
    private static List<Count> countBy(List<Object[]> rows, Function<Object[], String> key) {
        return rows.stream()
                .collect(Collectors.groupingBy(key, Collectors.counting()))
                .entrySet().stream()
                .map(e -> new Count(e.getKey(), e.getValue()))
                .sorted(Comparator.comparingLong(Count::count).reversed().thenComparing(Count::label))
                .toList();
    }

    /** Every enum value in its natural order, including zeros (so charts keep a stable shape). */
    private static List<Count> inEnumOrder(List<Object[]> rows, Function<Object[], String> key, Enum<?>[] values) {
        Map<String, Long> counts = rows.stream().collect(Collectors.groupingBy(key, Collectors.counting()));
        return Arrays.stream(values).map(v -> new Count(v.name(), counts.getOrDefault(v.name(), 0L))).toList();
    }
}
