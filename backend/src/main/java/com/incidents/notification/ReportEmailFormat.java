package com.incidents.notification;

import com.incidents.incident.Severity;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Shared pieces of the report notification emails: the summary block and the link. */
final class ReportEmailFormat {

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("MMM d, yyyy 'at' h:mm a", Locale.US);

    private ReportEmailFormat() {
    }

    static String summary(String reference, String title, String type, String location,
                          Severity severity, LocalDateTime occurredAt) {
        return """
                  Reference:  %s
                  Title:      %s
                  Type:       %s
                  Location:   %s
                  Severity:   %s
                  Occurred:   %s
                """.formatted(reference, title, type, location, label(severity), WHEN.format(occurredAt));
    }

    static String link(String frontendUrl, Long incidentId) {
        String base = frontendUrl.endsWith("/") ? frontendUrl.substring(0, frontendUrl.length() - 1) : frontendUrl;
        return base + "/reports/" + incidentId;
    }

    private static String label(Severity severity) {
        String name = severity.name();
        return name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
    }
}
