package com.incidents.incident;

import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds the WHERE clause for the reports lists from a scope + filters (JPA Criteria via Spring Data Specifications).
 * Each piece is optional; they're combined with AND.
 */
final class IncidentSpecs {

    private static final Pattern REFERENCE = Pattern.compile("^(?:IR-?)?0*(\\d{1,12})$", Pattern.CASE_INSENSITIVE);

    private IncidentSpecs() {
    }

    static Specification<Incident> build(ListScope scope, String username, IncidentSearch search) {
        List<Specification<Incident>> parts = new ArrayList<>();
        parts.add(scope(scope, username));
        parts.add(review(search.review() == null ? ReviewFilter.ALL : search.review(), username));
        if (search.status() != null) {
            parts.add((root, query, cb) -> cb.equal(root.get("status"), search.status()));
        }
        if (search.severity() != null) {
            parts.add((root, query, cb) -> cb.equal(root.get("severity"), search.severity()));
        }
        if (search.typeId() != null) {
            parts.add((root, query, cb) -> cb.equal(root.get("type").get("id"), search.typeId()));
        }
        if (search.locationId() != null) {
            parts.add((root, query, cb) -> cb.equal(root.get("location").get("id"), search.locationId()));
        }
        if (search.from() != null) {
            parts.add((root, query, cb) -> cb.greaterThanOrEqualTo(root.<LocalDateTime>get("occurredAt"), search.from().atStartOfDay()));
        }
        if (search.to() != null) {
            parts.add((root, query, cb) -> cb.lessThan(root.<LocalDateTime>get("occurredAt"), search.to().plusDays(1).atStartOfDay()));
        }
        if (search.q() != null && !search.q().isBlank()) {
            parts.add(text(search.q().trim()));
        }
        return Specification.allOf(parts);
    }

    private static Specification<Incident> scope(ListScope scope, String username) {
        return switch (scope) {
            case ALL -> (root, query, cb) -> cb.conjunction();
            case MINE -> (root, query, cb) -> cb.equal(root.get("reportedBy").get("username"), username);
            case ASSIGNED -> (root, query, cb) -> cb.equal(root.get("assignedTo").get("username"), username);
        };
    }

    private static Specification<Incident> review(ReviewFilter filter, String username) {
        return switch (filter) {
            case ALL -> (root, query, cb) -> cb.conjunction();
            case REVIEWED -> (root, query, cb) -> cb.isNotNull(root.get("reviewedAt"));
            case AWAITING_SUPERVISOR -> (root, query, cb) -> cb.and(
                    cb.isNull(root.get("reviewedAt")),
                    cb.isTrue(root.<Boolean>get("requiresSupervisorReview")),
                    cb.isNull(root.get("supervisorReviewedAt")));
            case AWAITING_ADMIN -> (root, query, cb) -> cb.and(
                    cb.isNull(root.get("reviewedAt")),
                    cb.or(cb.isFalse(root.<Boolean>get("requiresSupervisorReview")),
                            cb.isNotNull(root.get("supervisorReviewedAt"))));
            case MY_QUEUE -> (root, query, cb) -> cb.and(
                    cb.isNull(root.get("reviewedAt")),
                    cb.isTrue(root.<Boolean>get("requiresSupervisorReview")),
                    cb.isNull(root.get("supervisorReviewedAt")),
                    cb.equal(root.get("reportedBy").get("supervisor").get("username"), username));
        };
    }

    /** Title/description contains q, or q is a report reference ("IR-000014", "ir14", "14"). */
    private static Specification<Incident> text(String q) {
        String like = "%" + q.toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        Matcher ref = REFERENCE.matcher(q);
        Long id = ref.matches() ? Long.valueOf(ref.group(1)) : null;
        return (root, query, cb) -> {
            var matchesText = cb.or(
                    cb.like(cb.lower(root.<String>get("title")), like, '\\'),
                    cb.like(cb.lower(root.<String>get("description")), like, '\\'));
            return id == null ? matchesText : cb.or(matchesText, cb.equal(root.get("id"), id));
        };
    }
}
