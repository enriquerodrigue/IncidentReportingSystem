package com.incidents.user;

import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class UserControllerIntegrationTest {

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
    void adminCanListUsersSortedByUsername() throws Exception {
        mockMvc.perform(get("/api/users").header("Authorization", bearer("admin", ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].username").value("admin"))
                .andExpect(jsonPath("$[1].username").value("officer1"))
                .andExpect(jsonPath("$[0].passwordHash").doesNotExist());
    }

    @Test
    void officerCannotListUsers() throws Exception {
        mockMvc.perform(get("/api/users").header("Authorization", bearer("officer1", OFFICER_PASSWORD)))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousCannotListUsers() throws Exception {
        mockMvc.perform(get("/api/users"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminCanAssignAndClearAnOfficersSupervisor() throws Exception {
        User sup = userRepository.save(new User("super1", "super1@incidents.local",
                passwordEncoder.encode(OFFICER_PASSWORD), "Sam Supervisor", Role.SUPERVISOR));
        Long officerId = userRepository.findByUsername("officer1").orElseThrow().getId();
        String admin = bearer("admin", ADMIN_PASSWORD);

        mockMvc.perform(put("/api/users/" + officerId + "/supervisor").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"supervisorId\":" + sup.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.supervisor.username").value("super1"));

        mockMvc.perform(get("/api/users").header("Authorization", admin))
                .andExpect(jsonPath("$[?(@.username=='officer1')].supervisor.username").value("super1"));

        mockMvc.perform(put("/api/users/" + officerId + "/supervisor").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"supervisorId\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.supervisor").isEmpty());
    }

    @Test
    void supervisorMustBeAnActiveSupervisor() throws Exception {
        User other = userRepository.save(new User("officer2", "officer2@incidents.local",
                passwordEncoder.encode(OFFICER_PASSWORD), "Another Officer", Role.OFFICER));
        Long officerId = userRepository.findByUsername("officer1").orElseThrow().getId();

        mockMvc.perform(put("/api/users/" + officerId + "/supervisor").header("Authorization", bearer("admin", ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"supervisorId\":" + other.getId() + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.supervisorId").value("Choose an active supervisor"));
    }

    @Test
    void onlyOfficersGetASupervisor() throws Exception {
        User sup = userRepository.save(new User("super1", "super1@incidents.local",
                passwordEncoder.encode(OFFICER_PASSWORD), "Sam Supervisor", Role.SUPERVISOR));
        Long adminId = userRepository.findByUsername("admin").orElseThrow().getId();

        mockMvc.perform(put("/api/users/" + adminId + "/supervisor").header("Authorization", bearer("admin", ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"supervisorId\":" + sup.getId() + "}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void officerCanBeCreatedWithASupervisor() throws Exception {
        User sup = userRepository.save(new User("super1", "super1@incidents.local",
                passwordEncoder.encode(OFFICER_PASSWORD), "Sam Supervisor", Role.SUPERVISOR));

        mockMvc.perform(post("/api/auth/register").header("Authorization", bearer("admin", ADMIN_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "newofficer", "email", "newofficer@incidents.local",
                                "password", "a-strong-password", "fullName", "New Officer",
                                "role", "OFFICER", "supervisorId", sup.getId()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.supervisor.fullName").value("Sam Supervisor"));
    }

    @Test
    void supervisorCannotAssignSupervisors() throws Exception {
        User sup = userRepository.save(new User("super1", "super1@incidents.local",
                passwordEncoder.encode(OFFICER_PASSWORD), "Sam Supervisor", Role.SUPERVISOR));
        Long officerId = userRepository.findByUsername("officer1").orElseThrow().getId();

        mockMvc.perform(put("/api/users/" + officerId + "/supervisor").header("Authorization", bearer("super1", OFFICER_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"supervisorId\":" + sup.getId() + "}"))
                .andExpect(status().isForbidden());
    }

    private String bearer(String username, String password) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + objectMapper.readTree(body).get("token").asText();
    }
}
