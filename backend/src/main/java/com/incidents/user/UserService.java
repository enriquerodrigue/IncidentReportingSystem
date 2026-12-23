package com.incidents.user;

import com.incidents.auth.dto.UserResponse;
import com.incidents.auth.reset.PasswordResetService;
import com.incidents.common.BadRequestException;
import com.incidents.common.ConflictException;
import com.incidents.incident.dto.PersonRef;
import com.incidents.common.ResourceNotFoundException;
import org.springframework.context.annotation.Lazy;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Account management for admins: listing users, linking officers to supervisors,
 * enabling/disabling accounts, changing roles and sending reset links.
 *
 * Guard rails:
 *  - admins can't disable or change the role of their own account;
 *  - the last active admin can't be disabled or demoted;
 *  - a supervisor with officers assigned can't be disabled or demoted until they're reassigned
 *    (otherwise those officers couldn't submit reports).
 */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordResetService passwordResetService;

    public UserService(UserRepository userRepository, @Lazy PasswordResetService passwordResetService) {
        this.userRepository = userRepository;
        this.passwordResetService = passwordResetService;
    }

    @Transactional(readOnly = true)
    public List<UserResponse> listUsers() {
        return userRepository.findAllByOrderByUsernameAsc().stream().map(UserResponse::from).toList();
    }

    /** Sets (or clears, with null) an officer's supervisor. */
    @Transactional
    public UserResponse assignSupervisor(Long officerId, Long supervisorId) {
        User officer = userRepository.findById(officerId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (officer.getRole() != Role.OFFICER) {
            throw new BadRequestException("supervisorId", "Only officers can be assigned a supervisor");
        }
        officer.setSupervisor(supervisorId == null ? null : resolveSupervisor(supervisorId));
        return UserResponse.from(officer);
    }

    /** Enable or disable an account. Disabled users can't sign in, and their existing logins stop working. */
    @Transactional
    public UserResponse setActive(Long userId, boolean active, String actorUsername) {
        User user = find(userId);
        if (user.isActive() == active) {
            return UserResponse.from(user);
        }
        if (!active) {
            requireNotSelf(user, actorUsername, "You can't disable your own account.");
            requireNotLastAdmin(user, "You can't disable the last active admin.");
            requireNoOfficers(user, "disabling");
        }
        user.setActive(active);
        return UserResponse.from(user);
    }

    /** Change an account's role. Officers who stop being officers lose their supervisor link. */
    @Transactional
    public UserResponse changeRole(Long userId, Role role, String actorUsername) {
        User user = find(userId);
        if (user.getRole() == role) {
            return UserResponse.from(user);
        }
        requireNotSelf(user, actorUsername, "You can't change your own role.");
        if (user.getRole() == Role.ADMIN) {
            requireNotLastAdmin(user, "You can't change the role of the last active admin.");
        }
        if (user.getRole() == Role.SUPERVISOR) {
            requireNoOfficers(user, "changing the role of");
        }
        if (role != Role.OFFICER) {
            user.setSupervisor(null);
        }
        user.setRole(role);
        return UserResponse.from(user);
    }

    /** Emails the user a password reset link (the same link as "Forgot password?"). */
    @Transactional
    public void sendPasswordReset(Long userId) {
        User user = find(userId);
        if (!user.isActive()) {
            throw new ConflictException("Enable this account before sending a reset link.");
        }
        try {
            passwordResetService.sendLinkTo(user);
        } catch (MailException e) {
            throw new ConflictException("The email couldn't be sent. Check the mail server settings and try again.");
        }
    }

    /** Everyone a report can be assigned to: active accounts of any role. */
    @Transactional(readOnly = true)
    public List<PersonRef> assignableUsers() {
        return userRepository.findAllByOrderByUsernameAsc().stream()
                .filter(User::isActive)
                .map(PersonRef::from)
                .toList();
    }

    private User find(Long userId) {
        return userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private static void requireNotSelf(User user, String actorUsername, String message) {
        if (user.getUsername().equals(actorUsername)) {
            throw new ConflictException(message);
        }
    }

    private void requireNotLastAdmin(User user, String message) {
        if (user.getRole() == Role.ADMIN && user.isActive() && userRepository.countByRoleAndActiveTrue(Role.ADMIN) <= 1) {
            throw new ConflictException(message);
        }
    }

    private void requireNoOfficers(User user, String action) {
        if (user.getRole() != Role.SUPERVISOR) {
            return;
        }
        long officers = userRepository.countBySupervisor_Id(user.getId());
        if (officers > 0) {
            throw new ConflictException("%s supervises %d officer%s. Assign them to another supervisor before %s this account."
                    .formatted(user.getFullName(), officers, officers == 1 ? "" : "s", action));
        }
    }

    /** Looks up a user who may act as a supervisor: must exist, be active and have the SUPERVISOR role. */
    @Transactional(readOnly = true)
    public User resolveSupervisor(Long supervisorId) {
        return userRepository.findById(supervisorId)
                .filter(u -> u.getRole() == Role.SUPERVISOR && u.isActive())
                .orElseThrow(() -> new BadRequestException("supervisorId", "Choose an active supervisor"));
    }
}
