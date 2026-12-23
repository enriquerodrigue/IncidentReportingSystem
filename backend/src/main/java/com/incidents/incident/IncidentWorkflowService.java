package com.incidents.incident;

import com.incidents.common.BadRequestException;
import com.incidents.common.ConflictException;
import com.incidents.common.ResourceNotFoundException;
import com.incidents.incident.activity.ActivityItem;
import com.incidents.incident.activity.ActivityRecorder;
import com.incidents.incident.activity.EventType;
import com.incidents.incident.activity.IncidentComment;
import com.incidents.incident.activity.IncidentCommentRepository;
import com.incidents.incident.activity.IncidentEventRepository;
import com.incidents.incident.dto.IncidentDetail;
import com.incidents.user.User;
import com.incidents.user.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * The work on a report, separate from review (sign-off):
 *
 *   OPEN ──start──▶ IN_PROGRESS ──resolve──▶ RESOLVED ──close──▶ CLOSED
 *     └──────────────resolve──────────────────▲   └──reopen──▶ OPEN ◀──reopen──┘
 *
 *   start, resolve:  the assignee, or any supervisor/admin
 *   close, reopen:   supervisors and admins
 *   assign:          supervisors and admins (to any active user)
 *   comment:         anyone who can see the report
 *
 * Every change is written to the report's timeline.
 */
@Service
public class IncidentWorkflowService {

    private final IncidentService incidentService;
    private final UserRepository userRepository;
    private final IncidentCommentRepository commentRepository;
    private final IncidentEventRepository eventRepository;
    private final ActivityRecorder activity;
    private final Clock clock;

    public IncidentWorkflowService(IncidentService incidentService,
                                   UserRepository userRepository,
                                   IncidentCommentRepository commentRepository,
                                   IncidentEventRepository eventRepository,
                                   ActivityRecorder activity,
                                   Clock clock) {
        this.incidentService = incidentService;
        this.userRepository = userRepository;
        this.commentRepository = commentRepository;
        this.eventRepository = eventRepository;
        this.activity = activity;
        this.clock = clock;
    }

    /** Assign to an active user, or unassign with null. Supervisors and admins only (checked in the controller). */
    @Transactional
    public IncidentDetail assign(Long id, Long assigneeId, String actorUsername) {
        Incident incident = incidentService.findVisible(id, actorUsername, true);
        User actor = user(actorUsername);
        if (assigneeId == null) {
            if (incident.getAssignedTo() != null) {
                incident.assignTo(null);
                activity.record(incident, actor, EventType.UNASSIGNED);
            }
            return IncidentDetail.from(incident);
        }
        User assignee = userRepository.findById(assigneeId)
                .filter(User::isActive)
                .orElseThrow(() -> new BadRequestException("assigneeId", "Choose an active user"));
        if (incident.getAssignedTo() == null || !incident.getAssignedTo().getId().equals(assignee.getId())) {
            incident.assignTo(assignee);
            activity.record(incident, actor, EventType.ASSIGNED, assignee.getFullName());
        }
        return IncidentDetail.from(incident);
    }

    /** Move a report to a new status, if the transition and the user's role allow it. */
    @Transactional
    public IncidentDetail changeStatus(Long id, IncidentStatus target, String resolution,
                                       String actorUsername, boolean isSupervisorOrAdmin) {
        Incident incident = incidentService.findVisible(id, actorUsername, isSupervisorOrAdmin);
        boolean isAssignee = IncidentAccess.isAssignee(incident, actorUsername);
        IncidentStatus current = incident.getStatus();
        if (current == target) {
            return IncidentDetail.from(incident);
        }

        switch (target) {
            case IN_PROGRESS -> {
                requireAllowed(isSupervisorOrAdmin || isAssignee, "Only the assignee, a supervisor or an admin can start work.");
                requireFrom(current, target, IncidentStatus.OPEN);
                incident.start();
            }
            case RESOLVED -> {
                requireAllowed(isSupervisorOrAdmin || isAssignee, "Only the assignee, a supervisor or an admin can resolve a report.");
                requireFrom(current, target, IncidentStatus.OPEN, IncidentStatus.IN_PROGRESS);
                if (resolution == null || resolution.isBlank()) {
                    throw new BadRequestException("resolution", "Describe how it was resolved");
                }
                if (resolution.length() > 5000) {
                    throw new BadRequestException("resolution", "Keep it under 5000 characters");
                }
                incident.resolve(resolution.trim(), LocalDateTime.now(clock));
            }
            case CLOSED -> {
                requireAllowed(isSupervisorOrAdmin, "Only supervisors and admins can close a report.");
                requireFrom(current, target, IncidentStatus.RESOLVED);
                incident.close();
            }
            case OPEN -> {
                requireAllowed(isSupervisorOrAdmin, "Only supervisors and admins can reopen a report.");
                requireFrom(current, target, IncidentStatus.RESOLVED, IncidentStatus.CLOSED);
                incident.reopen();
            }
        }
        activity.record(incident, user(actorUsername), EventType.STATUS_CHANGED, target.name());
        return IncidentDetail.from(incident);
    }

    /** Anyone who can see the report can comment on it. */
    @Transactional
    public ActivityItem addComment(Long id, String body, String actorUsername, boolean isSupervisorOrAdmin) {
        Incident incident = incidentService.findVisible(id, actorUsername, isSupervisorOrAdmin);
        IncidentComment comment = commentRepository.save(
                new IncidentComment(incident, user(actorUsername), body.trim(), LocalDateTime.now(clock)));
        return ActivityItem.from(comment);
    }

    /** The report's timeline: events and comments together, oldest first. */
    @Transactional(readOnly = true)
    public List<ActivityItem> activity(Long id, String actorUsername, boolean isSupervisorOrAdmin) {
        incidentService.findVisible(id, actorUsername, isSupervisorOrAdmin); // access check
        return Stream.concat(
                        eventRepository.findByIncident_IdOrderByCreatedAtAscIdAsc(id).stream().map(ActivityItem::from),
                        commentRepository.findByIncident_IdOrderByCreatedAtAscIdAsc(id).stream().map(ActivityItem::from))
                .sorted(Comparator.comparing(ActivityItem::createdAt)            // MySQL keeps whole seconds, so
                        .thenComparing(ActivityItem::kind)                       // break ties: events before comments,
                        .thenComparingLong(i -> Long.parseLong(i.key().substring(2)))) // then in the order they were saved
                .toList();
    }

    private static void requireAllowed(boolean allowed, String message) {
        if (!allowed) {
            throw new AccessDeniedException(message);
        }
    }

    private static void requireFrom(IncidentStatus current, IncidentStatus target, IncidentStatus... allowedFrom) {
        for (IncidentStatus from : allowedFrom) {
            if (current == from) {
                return;
            }
        }
        throw new ConflictException("Can't change a report from %s to %s.".formatted(label(current), label(target)));
    }

    private static String label(IncidentStatus status) {
        return status.name().replace('_', ' ').toLowerCase();
    }

    private User user(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
