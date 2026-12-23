package com.incidents.user;

/**
 * The three access levels in the system.
 * Spring Security sees these as authorities named "ROLE_OFFICER", "ROLE_SUPERVISOR", "ROLE_ADMIN".
 */
public enum Role {
    OFFICER,     // logs incidents and updates their own reports
    SUPERVISOR,  // assigns and resolves incidents, sees everything
    ADMIN        // manages users, locations and incident types
}
