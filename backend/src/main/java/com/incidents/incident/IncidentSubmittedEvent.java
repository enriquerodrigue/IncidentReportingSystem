package com.incidents.incident;

import java.time.LocalDateTime;

/**
 * Published when an officer submits a report. Carries everything the supervisor email needs,
 * so the listener doesn't have to go back to the database.
 */
public record IncidentSubmittedEvent(
        Long incidentId,
        String reference,
        String title,
        String type,
        String location,
        Severity severity,
        LocalDateTime occurredAt,
        String officerName,
        String supervisorName,
        String supervisorEmail
) {}
