package com.incidents.incident;

import com.incidents.common.BadRequestException;
import com.incidents.common.ConflictException;
import com.incidents.common.PageResponse;
import com.incidents.common.ResourceNotFoundException;
import com.incidents.incident.activity.ActivityRecorder;
import com.incidents.incident.activity.EventType;
import com.incidents.incident.dto.CreateIncidentRequest;
import com.incidents.incident.dto.IncidentDetail;
import com.incidents.incident.dto.IncidentSummary;
import com.incidents.incident.dto.SubmittedReport;
import com.incidents.reference.IncidentType;
import com.incidents.reference.IncidentTypeRepository;
import com.incidents.reference.Location;
import com.incidents.reference.LocationRepository;
import com.incidents.user.Role;
import com.incidents.user.User;
import com.incidents.user.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Submitting, listing, opening and reviewing reports.
 * Status, assignment and comments live in IncidentWorkflowService.
 */
@Service
public class IncidentService {

    private static final int MAX_PAGE_SIZE = 100;

    private final IncidentRepository incidentRepository;
    private final LocationRepository locationRepository;
    private final IncidentTypeRepository incidentTypeRepository;
    private final UserRepository userRepository;
    private final ActivityRecorder activity;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public IncidentService(IncidentRepository incidentRepository,
                           LocationRepository locationRepository,
                           IncidentTypeRepository incidentTypeRepository,
                           UserRepository userRepository,
                           ActivityRecorder activity,
                           Clock clock,
                           ApplicationEventPublisher events) {
        this.incidentRepository = incidentRepository;
        this.locationRepository = locationRepository;
        this.incidentTypeRepository = incidentTypeRepository;
        this.userRepository = userRepository;
        this.activity = activity;
        this.clock = clock;
        this.events = events;
    }

    /** Saves a new report, recording the signed-in user as its author. */
    @Transactional
    public SubmittedReport submit(CreateIncidentRequest request, String authorUsername) {
        User author = userRepository.findWithSupervisorByUsername(authorUsername)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        boolean isOfficer = author.getRole() == Role.OFFICER;
        if (isOfficer && author.getSupervisor() == null) {
            throw new ConflictException("You need to be assigned to a supervisor before you can submit reports. "
                    + "Ask an admin to assign one.");
        }
        Location location = locationRepository.findById(request.locationId())
                .filter(Location::isActive)
                .orElseThrow(() -> new BadRequestException("locationId", "Unknown location"));
        IncidentType type = incidentTypeRepository.findById(request.typeId())
                .filter(IncidentType::isActive)
                .orElseThrow(() -> new BadRequestException("typeId", "Unknown incident type"));

        LocalDateTime now = LocalDateTime.now(clock);
        // A day of slack covers browsers in a different time zone from the server
        if (request.occurredAt().isAfter(now.plusDays(1))) {
            throw new BadRequestException("occurredAt", "Can't be in the future");
        }

        Incident incident = incidentRepository.save(new Incident(request.title().trim(), request.description().trim(),
                request.severity(), request.occurredAt(), location, type, author, now, isOfficer));
        activity.record(incident, author, EventType.SUBMITTED);

        // Emails are sent by listeners once this transaction commits (see the notification package)
        if (isOfficer) {
            User supervisor = author.getSupervisor();
            events.publishEvent(new IncidentSubmittedEvent(incident.getId(), incident.getReference(), incident.getTitle(),
                    type.getName(), location.getName(), incident.getSeverity(), incident.getOccurredAt(),
                    author.getFullName(), supervisor.getFullName(), supervisor.getEmail()));
        } else if (author.getRole() == Role.SUPERVISOR) {
            notifyAdmins(AdminNotificationEvent.Reason.SUBMITTED_BY_SUPERVISOR, incident, author);
        }
        return SubmittedReport.from(incident);
    }

    /**
     * A page of reports, newest first. scope ALL is for supervisors/admins (the controller checks that);
     * MINE and ASSIGNED are the user's own. Filters in search narrow it further.
     */
    @Transactional(readOnly = true)
    public PageResponse<IncidentSummary> search(ListScope scope, String username, IncidentSearch search, int page, int size) {
        var result = incidentRepository.findAll(IncidentSpecs.build(scope, username, search), newestFirst(page, size));
        return PageResponse.from(result, IncidentSummary::from);
    }

    /**
     * One report, for its author, its assignee, or any supervisor/admin.
     * Anyone else gets "not found", so the report's existence isn't revealed.
     */
    @Transactional(readOnly = true)
    public IncidentDetail get(Long id, String username, boolean isSupervisorOrAdmin) {
        return IncidentDetail.from(findVisible(id, username, isSupervisorOrAdmin));
    }

    /** Loads a report the user may see, or throws "not found". Shared with IncidentWorkflowService. */
    public Incident findVisible(Long id, String username, boolean isSupervisorOrAdmin) {
        return incidentRepository.findWithDetailsById(id)
                .filter(i -> IncidentAccess.canView(i, username, isSupervisorOrAdmin))
                .orElseThrow(() -> new ResourceNotFoundException("Report not found"));
    }

    /**
     * Supervisor review. Only the author's own supervisor can do it, only for officers' reports,
     * and only while no admin has reviewed it yet. Repeating it keeps the original record.
     */
    @Transactional
    public IncidentDetail markSupervisorReviewed(Long id, String supervisorUsername) {
        Incident incident = findForUpdate(id);
        requireResponsibleSupervisor(incident, supervisorUsername);
        if (!incident.isSupervisorReviewed()) {
            User supervisor = user(supervisorUsername);
            incident.markSupervisorReviewed(supervisor, LocalDateTime.now(clock));
            activity.record(incident, supervisor, EventType.SUPERVISOR_REVIEWED);
            notifyAdmins(AdminNotificationEvent.Reason.SUPERVISOR_REVIEWED, incident, supervisor);
        }
        return IncidentDetail.from(incident);
    }

    /** Undo the supervisor review. Not possible once an admin has reviewed (undo that first). */
    @Transactional
    public IncidentDetail clearSupervisorReview(Long id, String supervisorUsername) {
        Incident incident = findForUpdate(id);
        requireResponsibleSupervisor(incident, supervisorUsername);
        if (incident.isSupervisorReviewed()) {
            incident.clearSupervisorReview();
            activity.record(incident, user(supervisorUsername), EventType.SUPERVISOR_REVIEW_UNDONE);
        }
        return IncidentDetail.from(incident);
    }

    /**
     * Admin review. Available at any time: if the admin reviews before the supervisor has,
     * the supervisor step is no longer needed (and the supervisor can't review it afterwards).
     */
    @Transactional
    public IncidentDetail markReviewed(Long id, String adminUsername) {
        Incident incident = findForUpdate(id);
        if (!incident.isReviewed()) {
            User admin = user(adminUsername);
            incident.markReviewed(admin, LocalDateTime.now(clock));
            activity.record(incident, admin, EventType.ADMIN_REVIEWED);
        }
        return IncidentDetail.from(incident);
    }

    /** Undo the admin review, in case a report was marked by mistake. A skipped supervisor step becomes pending again. */
    @Transactional
    public IncidentDetail clearReview(Long id, String adminUsername) {
        Incident incident = findForUpdate(id);
        if (incident.isReviewed()) {
            incident.clearReview();
            activity.record(incident, user(adminUsername), EventType.ADMIN_REVIEW_UNDONE);
        }
        return IncidentDetail.from(incident);
    }

    private void requireResponsibleSupervisor(Incident incident, String username) {
        if (!incident.isRequiresSupervisorReview()) {
            throw new ConflictException("This report doesn't need a supervisor review.");
        }
        if (incident.isReviewed()) {
            throw new ConflictException("An admin has already reviewed this report.");
        }
        User responsible = incident.getResponsibleSupervisor();
        if (responsible == null || !responsible.getUsername().equals(username)) {
            throw new AccessDeniedException("Only the officer's assigned supervisor can review this report.");
        }
    }

    /** Queues an email to every active admin (sent after commit by AdminNotifier). */
    private void notifyAdmins(AdminNotificationEvent.Reason reason, Incident incident, User supervisor) {
        List<AdminNotificationEvent.Recipient> admins = userRepository.findAllByRoleAndActiveTrue(Role.ADMIN).stream()
                .map(a -> new AdminNotificationEvent.Recipient(a.getFullName(), a.getEmail()))
                .toList();
        if (admins.isEmpty()) {
            return;
        }
        events.publishEvent(new AdminNotificationEvent(reason, incident.getId(), incident.getReference(),
                incident.getTitle(), incident.getType().getName(), incident.getLocation().getName(),
                incident.getSeverity(), incident.getOccurredAt(), incident.getReportedBy().getFullName(),
                supervisor.getFullName(), admins));
    }

    private User user(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private Incident findForUpdate(Long id) {
        return incidentRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Report not found"));
    }

    private Pageable newestFirst(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE),
                Sort.by(Sort.Order.desc("reportedAt"), Sort.Order.desc("id")));
    }
}
