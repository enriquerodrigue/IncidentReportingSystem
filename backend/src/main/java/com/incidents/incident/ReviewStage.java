package com.incidents.incident;

/** Where a report is in the two-step review. */
public enum ReviewStage {
    /** Written by an officer; neither their supervisor nor an admin has reviewed it yet. */
    AWAITING_SUPERVISOR,
    /** Supervisor step done (or not needed); waiting for an admin. */
    AWAITING_ADMIN,
    /** An admin has reviewed it (with or without the supervisor step). */
    REVIEWED
}
