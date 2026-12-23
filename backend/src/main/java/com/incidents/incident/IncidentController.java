package com.incidents.incident;

import com.incidents.common.PageResponse;
import com.incidents.incident.activity.ActivityItem;
import com.incidents.incident.dto.CreateIncidentRequest;
import com.incidents.incident.dto.IncidentDetail;
import com.incidents.incident.dto.IncidentSummary;
import com.incidents.incident.dto.SubmittedReport;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * Submitting and listing
 *   POST   /api/incidents                    any signed-in user   submit (author = the logged-in account)
 *   GET    /api/incidents                    SUPERVISOR or ADMIN  every report
 *   GET    /api/incidents/mine               any signed-in user   reports I wrote
 *   GET    /api/incidents/assigned           any signed-in user   reports assigned to me
 *          all three lists accept: review, status, severity, typeId, locationId, from, to, q, page, size
 *   GET    /api/incidents/{id}               author, assignee, SUPERVISOR or ADMIN
 *
 * Review (sign-off). Officers' reports normally go to their supervisor first, then an admin; an admin can
 * review at any time, and if they go first the supervisor step is no longer needed.
 *   POST   /api/incidents/{id}/supervisor-review   the officer's assigned SUPERVISOR, before any admin review
 *   DELETE /api/incidents/{id}/supervisor-review   same supervisor, before any admin review (undo)
 *   POST   /api/incidents/{id}/review              ADMIN, any time
 *   DELETE /api/incidents/{id}/review              ADMIN (undo)
 *
 * Work (see IncidentWorkflowService for the rules)
 *   PUT    /api/incidents/{id}/assignee     SUPERVISOR or ADMIN   {"assigneeId": 5 | null}
 *   POST   /api/incidents/{id}/status       see rules             {"status": "RESOLVED", "resolution": "..."}
 *   GET    /api/incidents/{id}/activity     anyone who can see it  timeline of events and comments
 *   POST   /api/incidents/{id}/comments     anyone who can see it  {"body": "..."}
 */
@RestController
@RequestMapping("/api/incidents")
public class IncidentController {

    public record AssignRequest(Long assigneeId) {}

    public record StatusRequest(@NotNull IncidentStatus status, String resolution) {}

    public record CommentRequest(@NotBlank @Size(max = 2000) String body) {}

    private final IncidentService incidentService;
    private final IncidentWorkflowService workflowService;

    public IncidentController(IncidentService incidentService, IncidentWorkflowService workflowService) {
        this.incidentService = incidentService;
        this.workflowService = workflowService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SubmittedReport submit(@Valid @RequestBody CreateIncidentRequest request,
                                  @AuthenticationPrincipal UserDetails principal) {
        return incidentService.submit(request, principal.getUsername());
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPERVISOR', 'ADMIN')")
    public PageResponse<IncidentSummary> listAll(@AuthenticationPrincipal UserDetails principal,
                                                 @RequestParam(defaultValue = "ALL") ReviewFilter review,
                                                 @RequestParam(required = false) IncidentStatus status,
                                                 @RequestParam(required = false) Severity severity,
                                                 @RequestParam(required = false) Long typeId,
                                                 @RequestParam(required = false) Long locationId,
                                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                 @RequestParam(required = false) String q,
                                                 @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        var search = new IncidentSearch(review, status, severity, typeId, locationId, from, to, q);
        return incidentService.search(ListScope.ALL, principal.getUsername(), search, page, size);
    }

    @GetMapping("/mine")
    public PageResponse<IncidentSummary> mine(@AuthenticationPrincipal UserDetails principal,
                                              @RequestParam(defaultValue = "ALL") ReviewFilter review,
                                              @RequestParam(required = false) IncidentStatus status,
                                              @RequestParam(required = false) Severity severity,
                                              @RequestParam(required = false) Long typeId,
                                              @RequestParam(required = false) Long locationId,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                              @RequestParam(required = false) String q,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        var search = new IncidentSearch(review, status, severity, typeId, locationId, from, to, q);
        return incidentService.search(ListScope.MINE, principal.getUsername(), search, page, size);
    }

    @GetMapping("/assigned")
    public PageResponse<IncidentSummary> assigned(@AuthenticationPrincipal UserDetails principal,
                                                  @RequestParam(defaultValue = "ALL") ReviewFilter review,
                                                  @RequestParam(required = false) IncidentStatus status,
                                                  @RequestParam(required = false) Severity severity,
                                                  @RequestParam(required = false) Long typeId,
                                                  @RequestParam(required = false) Long locationId,
                                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                  @RequestParam(required = false) String q,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        var search = new IncidentSearch(review, status, severity, typeId, locationId, from, to, q);
        return incidentService.search(ListScope.ASSIGNED, principal.getUsername(), search, page, size);
    }

    @GetMapping("/{id}")
    public IncidentDetail get(@PathVariable Long id, @AuthenticationPrincipal UserDetails principal) {
        return incidentService.get(id, principal.getUsername(), isSupervisorOrAdmin(principal));
    }

    // --- review ---

    @PostMapping("/{id}/supervisor-review")
    @PreAuthorize("hasRole('SUPERVISOR')")
    public IncidentDetail markSupervisorReviewed(@PathVariable Long id, @AuthenticationPrincipal UserDetails principal) {
        return incidentService.markSupervisorReviewed(id, principal.getUsername());
    }

    @DeleteMapping("/{id}/supervisor-review")
    @PreAuthorize("hasRole('SUPERVISOR')")
    public IncidentDetail clearSupervisorReview(@PathVariable Long id, @AuthenticationPrincipal UserDetails principal) {
        return incidentService.clearSupervisorReview(id, principal.getUsername());
    }

    @PostMapping("/{id}/review")
    @PreAuthorize("hasRole('ADMIN')")
    public IncidentDetail markReviewed(@PathVariable Long id, @AuthenticationPrincipal UserDetails principal) {
        return incidentService.markReviewed(id, principal.getUsername());
    }

    @DeleteMapping("/{id}/review")
    @PreAuthorize("hasRole('ADMIN')")
    public IncidentDetail clearReview(@PathVariable Long id, @AuthenticationPrincipal UserDetails principal) {
        return incidentService.clearReview(id, principal.getUsername());
    }

    // --- work ---

    @PutMapping("/{id}/assignee")
    @PreAuthorize("hasAnyRole('SUPERVISOR', 'ADMIN')")
    public IncidentDetail assign(@PathVariable Long id, @RequestBody AssignRequest request,
                                 @AuthenticationPrincipal UserDetails principal) {
        return workflowService.assign(id, request.assigneeId(), principal.getUsername());
    }

    @PostMapping("/{id}/status")
    public IncidentDetail changeStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest request,
                                       @AuthenticationPrincipal UserDetails principal) {
        return workflowService.changeStatus(id, request.status(), request.resolution(),
                principal.getUsername(), isSupervisorOrAdmin(principal));
    }

    @GetMapping("/{id}/activity")
    public List<ActivityItem> activity(@PathVariable Long id, @AuthenticationPrincipal UserDetails principal) {
        return workflowService.activity(id, principal.getUsername(), isSupervisorOrAdmin(principal));
    }

    @PostMapping("/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public ActivityItem addComment(@PathVariable Long id, @Valid @RequestBody CommentRequest request,
                                   @AuthenticationPrincipal UserDetails principal) {
        return workflowService.addComment(id, request.body(), principal.getUsername(), isSupervisorOrAdmin(principal));
    }

    static boolean isSupervisorOrAdmin(UserDetails principal) {
        return principal.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_SUPERVISOR") || a.getAuthority().equals("ROLE_ADMIN"));
    }
}
