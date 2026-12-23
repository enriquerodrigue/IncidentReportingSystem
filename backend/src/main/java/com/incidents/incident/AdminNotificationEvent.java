package com.incidents.incident;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Published when a report needs an admin's attention. Carries everything the email needs,
 * including who to send it to, so the listener doesn't have to go back to the database.
 */
public record AdminNotificationEvent(
        Reason reason,
        Long incidentId,
        String reference,
        String title,
        String type,
        String location,
        Severity severity,
        LocalDateTime occurredAt,
        String authorName,
        String supervisorName,
        List<Recipient> recipients
) {
    public enum Reason {
        /** A supervisor reviewed one of their officer's reports; it's ready for the admin step. */
        SUPERVISOR_REVIEWED,
        /** A supervisor submitted their own report; it goes straight to admins. */
        SUBMITTED_BY_SUPERVISOR
    }

    public record Recipient(String name, String email) {}
}
