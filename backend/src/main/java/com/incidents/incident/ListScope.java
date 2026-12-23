package com.incidents.incident;

/** Which reports a list covers before filters are applied. */
public enum ListScope {
    /** Every report (supervisors and admins only) */
    ALL,
    /** Reports the user wrote */
    MINE,
    /** Reports assigned to the user */
    ASSIGNED
}
