package com.incidents.auth;

import com.incidents.auth.dto.AuthResponse;
import com.incidents.auth.dto.ChangePasswordRequest;
import com.incidents.auth.dto.LoginRequest;
import com.incidents.auth.dto.RegisterRequest;
import com.incidents.auth.dto.UserResponse;
import com.incidents.common.BadRequestException;
import com.incidents.common.DuplicateResourceException;
import com.incidents.common.ResourceNotFoundException;
import com.incidents.security.JwtService;
import com.incidents.user.Role;
import com.incidents.user.User;
import com.incidents.user.UserRepository;
import com.incidents.user.UserService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business logic for logging in and creating accounts. The controller stays thin and calls this.
 */
@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final UserService userService;

    public AuthService(AuthenticationManager authenticationManager,
                       UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       UserService userService) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.userService = userService;
    }

    /**
     * Checks the username and password. Spring loads the user via AppUserDetailsService and compares
     * the BCrypt hash; a wrong password or disabled account throws, which our error handler turns into 401.
     */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username(), request.password()));

        User user = userRepository.findByUsername(request.username())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        String token = jwtService.generateToken(user.getUsername(), user.getRole().name());
        return new AuthResponse(token, "Bearer", jwtService.getExpirationSeconds(), UserResponse.from(user));
    }

    /** Creates a new account with a hashed password. Rejects duplicate usernames and emails. */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        if (userRepository.existsByUsername(request.username())) {
            throw new DuplicateResourceException("Username already taken: " + request.username());
        }
        if (userRepository.existsByEmail(request.email())) {
            throw new DuplicateResourceException("Email already registered: " + request.email());
        }

        User user = new User(
                request.username(),
                request.email(),
                passwordEncoder.encode(request.password()),
                request.fullName(),
                request.role());

        user.setMustChangePassword(true); // the admin chose this password; the user must replace it at first login

        if (request.supervisorId() != null) {
            if (request.role() != Role.OFFICER) {
                throw new BadRequestException("supervisorId", "Only officers can be assigned a supervisor");
            }
            user.setSupervisor(userService.resolveSupervisor(request.supervisorId()));
        }

        return UserResponse.from(userRepository.save(user));
    }

    /** The signed-in user changes their own password (also how a temporary password is replaced). */
    @Transactional
    public UserResponse changePassword(String username, ChangePasswordRequest request) {
        User user = userRepository.findWithSupervisorByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("currentPassword", "Current password is incorrect");
        }
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new BadRequestException("newPassword", "Choose a password different from your current one");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setMustChangePassword(false);
        return UserResponse.from(user);
    }

    @Transactional(readOnly = true)
    public UserResponse currentUser(String username) {
        return userRepository.findWithSupervisorByUsername(username)
                .map(UserResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
