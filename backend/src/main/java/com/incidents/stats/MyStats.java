package com.incidents.stats;

/** Counts for the signed-in user's own home page. */
public record MyStats(
        long submitted,
        long awaitingReview,
        long reviewed,
        long assignedOpen,
        long supervisorQueue
) {}
