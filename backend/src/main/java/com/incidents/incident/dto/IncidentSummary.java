package com.incidents.incident.dto;

import com.incidents.incident.Incident;
import com.incidents.incident.IncidentStatus;
import com.incidents.incident.ReviewStage;
import com.incidents.incident.Severity;

import java.time.LocalDateTime;

/** One row of a reports table. */
public record IncidentSummary(
        Long id,
        String reference,
        String title,
        Severity severity,
        IncidentStatus status,
        String type,
        String location,
        LocalDateTime occurredAt,
        LocalDateTime reportedAt,
        PersonRef reportedBy,
        PersonRef assignedTo,
        ReviewStage reviewStage,
        boolean requiresSupervisorReview,
        PersonRef responsibleSupervisor,
        PersonRef supervisorReviewedBy,
        LocalDateTime supervisorReviewedAt,
        boolean reviewed,
        LocalDateTime reviewedAt,
        PersonRef reviewedBy
) {
    public static IncidentSummary from(Incident i) {
        return new IncidentSummary(i.getId(), i.getReference(), i.getTitle(), i.getSeverity(), i.getStatus(),
                i.getType().getName(), i.getLocation().getName(), i.getOccurredAt(), i.getReportedAt(),
                PersonRef.from(i.getReportedBy()), PersonRef.from(i.getAssignedTo()), i.getReviewStage(), i.isRequiresSupervisorReview(),
                PersonRef.from(i.getResponsibleSupervisor()), PersonRef.from(i.getSupervisorReviewedBy()),
                i.getSupervisorReviewedAt(), i.isReviewed(), i.getReviewedAt(), PersonRef.from(i.getReviewedBy()));
    }
}
