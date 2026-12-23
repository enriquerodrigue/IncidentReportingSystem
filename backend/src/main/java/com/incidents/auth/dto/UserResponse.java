package com.incidents.auth.dto;

import com.incidents.incident.dto.PersonRef;
import com.incidents.user.Role;
import com.incidents.user.User;

/** What the API exposes about a user. Deliberately leaves out the password hash. */
public record UserResponse(
        Long id,
        String username,
        String email,
        String fullName,
        Role role,
        boolean active,
        PersonRef supervisor,   // officers only; null if none assigned
        boolean mustChangePassword
) {
    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getUsername(), user.getEmail(),
                user.getFullName(), user.getRole(), user.isActive(), PersonRef.from(user.getSupervisor()),
                user.isMustChangePassword());
    }
}
