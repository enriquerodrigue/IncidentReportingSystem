package com.incidents.incident;

/** Who may open a report: its author, its assignee, and every supervisor and admin. */
final class IncidentAccess {

    private IncidentAccess() {
    }

    static boolean canView(Incident incident, String username, boolean isSupervisorOrAdmin) {
        return isSupervisorOrAdmin
                || incident.getReportedBy().getUsername().equals(username)
                || (incident.getAssignedTo() != null && incident.getAssignedTo().getUsername().equals(username));
    }

    static boolean isAssignee(Incident incident, String username) {
        return incident.getAssignedTo() != null && incident.getAssignedTo().getUsername().equals(username);
    }
}
