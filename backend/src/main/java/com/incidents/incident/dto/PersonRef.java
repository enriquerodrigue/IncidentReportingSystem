package com.incidents.incident.dto;

import com.incidents.user.User;

/** Short "who" for a report: enough to identify the author without exposing the whole account. */
public record PersonRef(Long id, String username, String fullName) {
    public static PersonRef from(User user) {
        return user == null ? null : new PersonRef(user.getId(), user.getUsername(), user.getFullName());
    }
}
