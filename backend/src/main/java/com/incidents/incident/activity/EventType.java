package com.incidents.incident.activity;

/** Things that can happen to a report, shown on its timeline. */
public enum EventType {
    SUBMITTED,
    SUPERVISOR_REVIEWED,
    SUPERVISOR_REVIEW_UNDONE,
    ADMIN_REVIEWED,
    ADMIN_REVIEW_UNDONE,
    ASSIGNED,
    UNASSIGNED,
    STATUS_CHANGED
}
