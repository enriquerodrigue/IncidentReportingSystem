package com.incidents.auth.reset;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.incidents.mail.EmailService;
import com.incidents.user.Role;
import com.incidents.user.User;
import com.incidents.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Full flow over HTTP. The real mailer is replaced by a mock so we can read the "sent" email. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PasswordResetIntegrationTest {

    private static final String OLD_PASSWORD = "officer-pass-123";
    private static final String NEW_PASSWORD = "brand-new-pass-456";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @MockitoBean private EmailService emailService;

    @BeforeEach
    void createOfficer() {
        userRepository.save(new User("officer1", "officer1@incidents.local",
                passwordEncoder.encode(OLD_PASSWORD), "Test Officer", Role.OFFICER));
    }

    @Test
    void fullResetFlowChangesThePassword() throws Exception {
        forgot("Officer1@Incidents.local").andExpect(status().isAccepted()); // email match ignores case
        String token = lastEmailedToken(1);

        reset(token, NEW_PASSWORD).andExpect(status().isNoContent());

        login(NEW_PASSWORD).andExpect(status().isOk());
        login(OLD_PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void aLinkWorksOnlyOnce() throws Exception {
        forgot("officer1@incidents.local");
        String token = lastEmailedToken(1);

        reset(token, NEW_PASSWORD).andExpect(status().isNoContent());
        reset(token, "yet-another-pass-789")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("This reset link is invalid or has expired. Please request a new one."));
    }

    @Test
    void requestingAgainCancelsTheOlderLink() throws Exception {
        forgot("officer1@incidents.local");
        String firstToken = lastEmailedToken(1);
        forgot("officer1@incidents.local");
        String secondToken = lastEmailedToken(2);

        reset(firstToken, NEW_PASSWORD).andExpect(status().isBadRequest());
        reset(secondToken, NEW_PASSWORD).andExpect(status().isNoContent());
    }

    @Test
    void unknownEmailGetsTheSameAnswerButNoEmail() throws Exception {
        forgot("nobody@incidents.local").andExpect(status().isAccepted());
        verify(emailService, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void madeUpTokenIsRejected() throws Exception {
        reset("not-a-real-token", NEW_PASSWORD).andExpect(status().isBadRequest());
    }

    @Test
    void shortNewPasswordIsRejected() throws Exception {
        reset("whatever", "short")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.newPassword").exists());
    }

    @Test
    void invalidEmailIsRejected() throws Exception {
        forgot("not-an-email")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").exists());
    }

    // --- helpers ---

    private ResultActions forgot(String email) throws Exception {
        return mockMvc.perform(post("/api/auth/forgot-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", email))));
    }

    private ResultActions reset(String token, String newPassword) throws Exception {
        return mockMvc.perform(post("/api/auth/reset-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("token", token, "newPassword", newPassword))));
    }

    private ResultActions login(String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("username", "officer1", "password", password))));
    }

    /** Reads the reset link out of the most recent of `count` emails sent so far. */
    private String lastEmailedToken(int count) {
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(emailService, times(count)).send(eq("officer1@incidents.local"), anyString(), body.capture());
        return PasswordResetServiceTest.extractToken(body.getValue());
    }
}
