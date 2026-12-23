package com.incidents.incident.dto;

import com.incidents.incident.Incident;
import com.incidents.incident.IncidentStatus;

import java.time.LocalDateTime;

/** Receipt returned to whoever submitted a report. Deliberately does not echo the content back. */
public record SubmittedReport(Long id, String reference, IncidentStatus status, LocalDateTime reportedAt) {
    public static SubmittedReport from(Incident incident) {
        return new SubmittedReport(incident.getId(), incident.getReference(), incident.getStatus(), incident.getReportedAt());
    }
}
