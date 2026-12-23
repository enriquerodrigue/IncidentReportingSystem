package com.incidents.incident;

import com.incidents.reference.IncidentType;
import com.incidents.reference.Location;
import com.incidents.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/** One incident report (incidents table from V1). Every report belongs to the user who wrote it. */
@Entity
@Table(name = "incidents")
public class Incident {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private Severity severity;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private IncidentStatus status = IncidentStatus.OPEN;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    @Column(name = "reported_at", nullable = false, updatable = false)
    private LocalDateTime reportedAt;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "location_id", nullable = false)
    private Location location;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "type_id", nullable = false)
    private IncidentType type;

    /** The signed-in account that submitted the report. Required: there are no anonymous reports. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reported_by", nullable = false, updatable = false)
    private User reportedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_to")
    private User assignedTo;

    @Column(columnDefinition = "TEXT")
    private String resolution;

    /** TRUE when an officer wrote the report: it goes to their supervisor first (unless an admin reviews it first). */
    @Column(name = "requires_supervisor_review", nullable = false, updatable = false)
    private boolean requiresSupervisorReview;

    /** Supervisor review. Both NULL until then (and stay NULL if an admin reviewed first). */
    @Column(name = "supervisor_reviewed_at")
    private LocalDateTime supervisorReviewedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "supervisor_reviewed_by")
    private User supervisorReviewedBy;

    /** Admin review (final). Both NULL until then. */
    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private User reviewedBy;

    protected Incident() {
    }

    public Incident(String title, String description, Severity severity, LocalDateTime occurredAt,
                    Location location, IncidentType type, User reportedBy, LocalDateTime reportedAt,
                    boolean requiresSupervisorReview) {
        this.title = title;
        this.description = description;
        this.severity = severity;
        this.occurredAt = occurredAt;
        this.location = location;
        this.type = type;
        this.reportedBy = reportedBy;
        this.reportedAt = reportedAt;
        this.requiresSupervisorReview = requiresSupervisorReview;
    }

    /** Human-friendly reference shown to the reporter and supervisors, e.g. IR-000042. */
    public String getReference() {
        return id == null ? null : "IR-%06d".formatted(id);
    }

    /** Admin step done. */
    public boolean isReviewed() {
        return reviewedAt != null;
    }

    public boolean isSupervisorReviewed() {
        return supervisorReviewedAt != null;
    }

    public ReviewStage getReviewStage() {
        if (isReviewed()) return ReviewStage.REVIEWED;
        if (requiresSupervisorReview && !isSupervisorReviewed()) return ReviewStage.AWAITING_SUPERVISOR;
        return ReviewStage.AWAITING_ADMIN;
    }

    /** Who should do the supervisor step: the author's current supervisor (null if not needed or none assigned). */
    public User getResponsibleSupervisor() {
        return requiresSupervisorReview ? reportedBy.getSupervisor() : null;
    }

    public void markSupervisorReviewed(User supervisor, LocalDateTime when) {
        this.supervisorReviewedBy = supervisor;
        this.supervisorReviewedAt = when;
    }

    // --- work status ---

    public void assignTo(User assignee) {
        this.assignedTo = assignee;
    }

    /** OPEN -> IN_PROGRESS */
    public void start() {
        this.status = IncidentStatus.IN_PROGRESS;
    }

    /** OPEN / IN_PROGRESS -> RESOLVED, with notes on what was done */
    public void resolve(String resolution, LocalDateTime when) {
        this.status = IncidentStatus.RESOLVED;
        this.resolution = resolution;
        this.resolvedAt = when;
    }

    /** RESOLVED -> CLOSED */
    public void close() {
        this.status = IncidentStatus.CLOSED;
    }

    /** RESOLVED / CLOSED -> OPEN. The last resolution notes are kept for reference until it's resolved again. */
    public void reopen() {
        this.status = IncidentStatus.OPEN;
        this.resolvedAt = null;
    }

    public void clearSupervisorReview() {
        this.supervisorReviewedBy = null;
        this.supervisorReviewedAt = null;
    }

    public void markReviewed(User reviewer, LocalDateTime when) {
        this.reviewedBy = reviewer;
        this.reviewedAt = when;
    }

    public void clearReview() {
        this.reviewedBy = null;
        this.reviewedAt = null;
    }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public Severity getSeverity() { return severity; }
    public IncidentStatus getStatus() { return status; }
    public LocalDateTime getOccurredAt() { return occurredAt; }
    public LocalDateTime getReportedAt() { return reportedAt; }
    public LocalDateTime getResolvedAt() { return resolvedAt; }
    public Location getLocation() { return location; }
    public IncidentType getType() { return type; }
    public User getReportedBy() { return reportedBy; }
    public User getAssignedTo() { return assignedTo; }
    public String getResolution() { return resolution; }
    public boolean isRequiresSupervisorReview() { return requiresSupervisorReview; }
    public LocalDateTime getSupervisorReviewedAt() { return supervisorReviewedAt; }
    public User getSupervisorReviewedBy() { return supervisorReviewedBy; }
    public LocalDateTime getReviewedAt() { return reviewedAt; }
    public User getReviewedBy() { return reviewedBy; }
}
