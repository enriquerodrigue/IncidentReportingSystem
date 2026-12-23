package com.incidents.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.incidents.user.Role;
import com.incidents.user.User;
import com.incidents.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Starts the whole app against an in-memory H2 database (Flyway runs V1 and V2, so the
 * seeded admin exists) and calls the endpoints through MockMvc, like a real HTTP client would.
 * @Transactional rolls back each test's changes so tests don't affect each other.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuthControllerIntegrationTest {

    private static final String ADMIN_PASSWORD = "ChangeMe!2026"; // seeded by V2__seed_dev_admin.sql
    private static final String OFFICER_PASSWORD = "officer-pass-123";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @BeforeEach
    void createOfficer() {
        userRepository.save(new User("officer1", "officer1@incidents.local",
                passwordEncoder.encode(OFFICER_PASSWORD), "Test Officer", Role.OFFICER));
    }

    @Test
    void loginWithCorrectPasswordReturnsToken() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("admin", ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.role").value("ADMIN"))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist());
    }

    @Test
    void loginWithWrongPasswordReturns401() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("admin", "wrong-password")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginWithMissingFieldsReturns400() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.username").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void meWithoutTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void meWithInvalidTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void meWithTokenReturnsCurrentUser() throws Exception {
        String token = loginAndGetToken("officer1", OFFICER_PASSWORD);

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("officer1"))
                .andExpect(jsonPath("$.role").value("OFFICER"));
    }

    @Test
    void adminCanRegisterNewUser() throws Exception {
        String token = loginAndGetToken("admin", ADMIN_PASSWORD);

        mockMvc.perform(post("/api/auth/register")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson("supervisor1", "supervisor1@incidents.local")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("supervisor1"))
                .andExpect(jsonPath("$.role").value("SUPERVISOR"));
    }

    @Test
    void officerCannotRegisterUsers() throws Exception {
        String token = loginAndGetToken("officer1", OFFICER_PASSWORD);

        mockMvc.perform(post("/api/auth/register")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson("sneaky", "sneaky@incidents.local")))
                .andExpect(status().isForbidden());
    }

    @Test
    void registeringDuplicateUsernameReturns409() throws Exception {
        String token = loginAndGetToken("admin", ADMIN_PASSWORD);

        mockMvc.perform(post("/api/auth/register")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson("officer1", "another@incidents.local")))
                .andExpect(status().isConflict());
    }

    @Test
    void deactivatedUserCannotLogIn() throws Exception {
        User officer = userRepository.findByUsername("officer1").orElseThrow();
        officer.setActive(false);
        userRepository.save(officer);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("officer1", OFFICER_PASSWORD)))
                .andExpect(status().isUnauthorized());
    }

    // --- helpers ---

    private String loginAndGetToken(String username, String password) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(username, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(body);
        return json.get("token").asText();
    }

    private String loginJson(String username, String password) throws Exception {
        return objectMapper.writeValueAsString(new java.util.LinkedHashMap<>(java.util.Map.of(
                "username", username, "password", password)));
    }

    private String registerJson(String username, String email) throws Exception {
        return objectMapper.writeValueAsString(java.util.Map.of(
                "username", username,
                "email", email,
                "password", "a-strong-password",
                "fullName", "New User",
                "role", "SUPERVISOR"));
    }
}
