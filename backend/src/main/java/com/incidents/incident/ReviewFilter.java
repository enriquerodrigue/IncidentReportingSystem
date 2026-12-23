package com.incidents.incident;

/** ?review= filter on GET /api/incidents */
public enum ReviewFilter {
    ALL,
    AWAITING_SUPERVISOR,
    AWAITING_ADMIN,
    REVIEWED,
    /** For a supervisor: reports from their own officers that are waiting for them. */
    MY_QUEUE
}
