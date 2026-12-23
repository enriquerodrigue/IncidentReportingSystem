package com.incidents.incident.dto;

import com.incidents.incident.Incident;
import com.incidents.incident.IncidentStatus;
import com.incidents.incident.ReviewStage;
import com.incidents.incident.Severity;

import java.time.LocalDateTime;

/** Full content of one report: for its author, supervisors and admins. */
public record IncidentDetail(
        Long id,
        String reference,
        String title,
        String description,
        Severity severity,
        IncidentStatus status,
        String type,
        String location,
        String building,
        String floor,
        LocalDateTime occurredAt,
        LocalDateTime reportedAt,
        PersonRef reportedBy,
        String reporterEmail,
        PersonRef assignedTo,
        String resolution,
        LocalDateTime resolvedAt,
        ReviewStage reviewStage,
        boolean requiresSupervisorReview,
        PersonRef responsibleSupervisor,
        PersonRef supervisorReviewedBy,
        LocalDateTime supervisorReviewedAt,
        boolean reviewed,
        LocalDateTime reviewedAt,
        PersonRef reviewedBy
) {
    public static IncidentDetail from(Incident i) {
        return new IncidentDetail(i.getId(), i.getReference(), i.getTitle(), i.getDescription(), i.getSeverity(),
                i.getStatus(), i.getType().getName(), i.getLocation().getName(), i.getLocation().getBuilding(),
                i.getLocation().getFloor(), i.getOccurredAt(), i.getReportedAt(), PersonRef.from(i.getReportedBy()),
                i.getReportedBy().getEmail(), PersonRef.from(i.getAssignedTo()), i.getResolution(), i.getResolvedAt(),
                i.getReviewStage(), i.isRequiresSupervisorReview(), PersonRef.from(i.getResponsibleSupervisor()),
                PersonRef.from(i.getSupervisorReviewedBy()), i.getSupervisorReviewedAt(),
                i.isReviewed(), i.getReviewedAt(), PersonRef.from(i.getReviewedBy()));
    }
}
