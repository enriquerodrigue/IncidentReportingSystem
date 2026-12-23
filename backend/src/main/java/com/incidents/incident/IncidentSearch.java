package com.incidents.incident;

import java.time.LocalDate;

/**
 * Filters for the reports lists. Every field is optional (null = don't filter on it).
 * from/to are inclusive dates on when the incident occurred.
 * q matches the title or description (case-insensitive), or a reference like "IR-000014" / "14".
 */
public record IncidentSearch(
        ReviewFilter review,
        IncidentStatus status,
        Severity severity,
        Long typeId,
        Long locationId,
        LocalDate from,
        LocalDate to,
        String q
) {
    public static IncidentSearch none() {
        return new IncidentSearch(ReviewFilter.ALL, null, null, null, null, null, null, null);
    }
}
