package com.incidents.user;

import com.incidents.auth.dto.UserResponse;
import com.incidents.incident.dto.PersonRef;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * ADMIN only (class level), except where a method says otherwise:
 *   GET  /api/users                       every account, sorted by username
 *   PUT  /api/users/{id}/supervisor       {"supervisorId": 5 | null}
 *   PUT  /api/users/{id}/active           {"active": false}   disable / re-enable
 *   PUT  /api/users/{id}/role             {"role": "SUPERVISOR"}
 *   POST /api/users/{id}/password-reset   email them a reset link
 *   GET  /api/users/assignable            SUPERVISOR or ADMIN: who a report can be assigned to
 * New accounts are created through POST /api/auth/register (also ADMIN only).
 */
@RestController
@RequestMapping("/api/users")
@PreAuthorize("hasRole('ADMIN')")
public class UserController {

    public record AssignSupervisorRequest(Long supervisorId) {}

    public record ActiveRequest(@NotNull Boolean active) {}

    public record RoleRequest(@NotNull Role role) {}

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public List<UserResponse> listUsers() {
        return userService.listUsers();
    }

    @PutMapping("/{id}/supervisor")
    public UserResponse assignSupervisor(@PathVariable Long id, @RequestBody AssignSupervisorRequest request) {
        return userService.assignSupervisor(id, request.supervisorId());
    }

    @PutMapping("/{id}/active")
    public UserResponse setActive(@PathVariable Long id, @Valid @RequestBody ActiveRequest request,
                                  @AuthenticationPrincipal UserDetails principal) {
        return userService.setActive(id, request.active(), principal.getUsername());
    }

    @PutMapping("/{id}/role")
    public UserResponse changeRole(@PathVariable Long id, @Valid @RequestBody RoleRequest request,
                                   @AuthenticationPrincipal UserDetails principal) {
        return userService.changeRole(id, request.role(), principal.getUsername());
    }

    @PostMapping("/{id}/password-reset")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void sendPasswordReset(@PathVariable Long id) {
        userService.sendPasswordReset(id);
    }

    @GetMapping("/assignable")
    @PreAuthorize("hasAnyRole('SUPERVISOR', 'ADMIN')") // overrides the class-level ADMIN rule
    public List<PersonRef> assignable() {
        return userService.assignableUsers();
    }
}
