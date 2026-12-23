package com.incidents.auth.reset;

import com.incidents.common.InvalidResetTokenException;
import com.incidents.mail.EmailService;
import com.incidents.user.User;
import com.incidents.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;

/**
 * "Forgot password" flow:
 *  1. requestReset(email): if an active account has that email, create a random token, store only its
 *     SHA-256 hash, and email a link containing the token. Same response whether or not the email exists,
 *     so the endpoint can't be used to discover which emails have accounts.
 *  2. resetPassword(token, newPassword): hash the token, find a matching unused, unexpired row,
 *     set the new BCrypt password, and retire the token (and any other open ones for that user).
 */
@Service
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final int TOKEN_BYTES = 32; // 256 bits of randomness

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final String frontendUrl;
    private final long expirationMinutes;

    public PasswordResetService(UserRepository userRepository,
                                PasswordResetTokenRepository tokenRepository,
                                PasswordEncoder passwordEncoder,
                                EmailService emailService,
                                Clock clock,
                                @Value("${app.frontend-url}") String frontendUrl,
                                @Value("${app.password-reset.expiration-minutes}") long expirationMinutes) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.clock = clock;
        this.frontendUrl = frontendUrl.endsWith("/") ? frontendUrl.substring(0, frontendUrl.length() - 1) : frontendUrl;
        this.expirationMinutes = expirationMinutes;
    }

    @Transactional
    public void requestReset(String email) {
        User user = userRepository.findByEmailIgnoreCase(email.trim()).orElse(null);
        if (user == null || !user.isActive()) {
            log.info("Password reset requested for unknown or disabled email");
            return; // say nothing different to the caller
        }

        try {
            sendLinkTo(user);
        } catch (RuntimeException e) {
            // Don't reveal mail problems to the caller (that would leak that the account exists); log them instead
            log.error("Could not send password reset email to user id {}", user.getId(), e);
        }
    }

    /**
     * Admin-triggered: emails this user a fresh reset link. Unlike requestReset, a mail failure is
     * reported (the admin already knows the account exists and needs to know if it didn't go out).
     */
    @Transactional
    public void sendLinkTo(User user) {
        LocalDateTime now = LocalDateTime.now(clock);
        tokenRepository.invalidateOpenTokens(user, now); // only the newest link works

        String token = newToken();
        tokenRepository.save(new PasswordResetToken(user, sha256(token), now.plusMinutes(expirationMinutes)));

        String link = frontendUrl + "/reset-password?token=" + token;
        emailService.send(user.getEmail(), "Reset your Incident Reporting password", emailBody(user, link));
    }

    @Transactional
    public void resetPassword(String token, String newPassword) {
        LocalDateTime now = LocalDateTime.now(clock);
        PasswordResetToken resetToken = tokenRepository.findByTokenHash(sha256(token))
                .filter(t -> t.isUsable(now))
                .orElseThrow(InvalidResetTokenException::new);

        // Read the account fresh instead of through the token: if the persistence context was cleared earlier
        // in the same transaction (invalidateOpenTokens does that), the token's user can be a detached copy,
        // and a new password set on it would silently never be saved.
        User user = userRepository.findById(resetToken.getUser().getId())
                .orElseThrow(InvalidResetTokenException::new);
        if (!user.isActive()) {
            throw new InvalidResetTokenException();
        }

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setMustChangePassword(false); // they just chose their own password
        resetToken.markUsed(now);
        tokenRepository.invalidateOpenTokens(user, now);
    }

    private String emailBody(User user, String link) {
        return """
                Hi %s,

                Someone (hopefully you) asked to reset the password for your Incident Reporting account (%s).

                Open this link to choose a new password. It works once and expires in %d minutes:

                %s

                If you didn't ask for this, you can ignore this email. Your password won't change.
                """.formatted(user.getFullName(), user.getUsername(), expirationMinutes, link);
    }

    /** Random, URL-safe token for the emailed link. */
    private String newToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
