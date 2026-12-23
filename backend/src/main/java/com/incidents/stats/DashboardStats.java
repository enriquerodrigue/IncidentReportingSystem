package com.incidents.stats;

import java.time.LocalDate;
import java.util.List;

/**
 * Everything the supervisor/admin dashboard shows.
 * The "by..." breakdowns cover incidents that occurred between from and to (inclusive);
 * the queue counts (openWork, awaitingSupervisor, awaitingAdmin) are for right now, whatever the dates.
 */
public record DashboardStats(
        LocalDate from,
        LocalDate to,
        long total,
        long openWork,
        long awaitingSupervisor,
        long awaitingAdmin,
        List<Count> byLocation,
        List<Count> byType,
        List<Count> bySeverity,
        List<Count> byStatus,
        List<Count> byHourOfDay,
        List<Count> byDay
) {
    public record Count(String label, long count) {}
}
