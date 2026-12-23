package com.incidents.auth.reset;

import com.incidents.common.InvalidResetTokenException;
import com.incidents.mail.EmailService;
import com.incidents.user.Role;
import com.incidents.user.User;
import com.incidents.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit tests with Mockito fakes and a fixed clock, so expiry can be tested without waiting. */
@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-18T15:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final LocalDateTime NOW_LDT = LocalDateTime.now(CLOCK);

    @Mock private UserRepository userRepository;
    @Mock private PasswordResetTokenRepository tokenRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private EmailService emailService;

    private PasswordResetService service;
    private User officer;

    @BeforeEach
    void setUp() {
        service = new PasswordResetService(userRepository, tokenRepository, passwordEncoder, emailService,
                CLOCK, "http://localhost:5173/", 30);
        officer = new User("officer1", "officer1@incidents.local", "old-hash", "Test Officer", Role.OFFICER);
    }

    @Test
    void emailsALinkAndStoresOnlyTheTokenHash() {
        when(userRepository.findByEmailIgnoreCase("officer1@incidents.local")).thenReturn(Optional.of(officer));

        service.requestReset("  officer1@incidents.local ");

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(emailService).send(eq("officer1@incidents.local"), anyString(), body.capture());
        String token = extractToken(body.getValue());
        assertThat(body.getValue()).contains("http://localhost:5173/reset-password?token=");

        ArgumentCaptor<PasswordResetToken> saved = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(tokenRepository).save(saved.capture());
        assertThat(saved.getValue().getTokenHash()).isEqualTo(PasswordResetService.sha256(token)).isNotEqualTo(token);
        assertThat(saved.getValue().getExpiresAt()).isEqualTo(NOW_LDT.plusMinutes(30));
        verify(tokenRepository).invalidateOpenTokens(officer, NOW_LDT);
    }

    @Test
    void unknownEmailSendsNothing() {
        when(userRepository.findByEmailIgnoreCase("nobody@incidents.local")).thenReturn(Optional.empty());

        service.requestReset("nobody@incidents.local");

        verify(emailService, never()).send(anyString(), anyString(), anyString());
        verify(tokenRepository, never()).save(any());
    }

    @Test
    void disabledAccountSendsNothing() {
        officer.setActive(false);
        when(userRepository.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(officer));

        service.requestReset("officer1@incidents.local");

        verify(emailService, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void mailServerFailureIsNotShownToTheCaller() {
        when(userRepository.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(officer));
        doThrow(new RuntimeException("SMTP down")).when(emailService).send(anyString(), anyString(), anyString());

        service.requestReset("officer1@incidents.local"); // must not throw
    }

    @Test
    void validTokenSetsNewPasswordAndIsUsedUp() {
        PasswordResetToken token = new PasswordResetToken(officer, PasswordResetService.sha256("abc"), NOW_LDT.plusMinutes(5));
        when(tokenRepository.findByTokenHash(PasswordResetService.sha256("abc"))).thenReturn(Optional.of(token));
        when(passwordEncoder.encode("new-password-123")).thenReturn("new-hash");
        when(userRepository.findById(any())).thenReturn(Optional.of(officer));

        service.resetPassword("abc", "new-password-123");

        assertThat(officer.getPasswordHash()).isEqualTo("new-hash");
        assertThat(token.getUsedAt()).isEqualTo(NOW_LDT);
        verify(tokenRepository).invalidateOpenTokens(officer, NOW_LDT);
    }

    @Test
    void expiredTokenIsRejected() {
        PasswordResetToken token = new PasswordResetToken(officer, PasswordResetService.sha256("abc"), NOW_LDT.minusSeconds(1));
        when(tokenRepository.findByTokenHash(anyString())).thenReturn(Optional.of(token));

        assertThatThrownBy(() -> service.resetPassword("abc", "new-password-123"))
                .isInstanceOf(InvalidResetTokenException.class);
        assertThat(officer.getPasswordHash()).isEqualTo("old-hash");
    }

    @Test
    void usedTokenIsRejected() {
        PasswordResetToken token = new PasswordResetToken(officer, PasswordResetService.sha256("abc"), NOW_LDT.plusMinutes(5));
        token.markUsed(NOW_LDT.minusMinutes(1));
        when(tokenRepository.findByTokenHash(anyString())).thenReturn(Optional.of(token));

        assertThatThrownBy(() -> service.resetPassword("abc", "new-password-123"))
                .isInstanceOf(InvalidResetTokenException.class);
    }

    @Test
    void unknownTokenIsRejected() {
        when(tokenRepository.findByTokenHash(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resetPassword("made-up", "new-password-123"))
                .isInstanceOf(InvalidResetTokenException.class);
    }

    @Test
    void disabledAccountCannotReset() {
        officer.setActive(false);
        PasswordResetToken token = new PasswordResetToken(officer, PasswordResetService.sha256("abc"), NOW_LDT.plusMinutes(5));
        when(tokenRepository.findByTokenHash(anyString())).thenReturn(Optional.of(token));
        when(userRepository.findById(any())).thenReturn(Optional.of(officer));

        assertThatThrownBy(() -> service.resetPassword("abc", "new-password-123"))
                .isInstanceOf(InvalidResetTokenException.class);
    }

    static String extractToken(String emailBody) {
        Matcher matcher = Pattern.compile("token=([A-Za-z0-9_-]+)").matcher(emailBody);
        assertThat(matcher.find()).as("email contains a reset link").isTrue();
        return matcher.group(1);
    }
}
