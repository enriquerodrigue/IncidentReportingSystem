package com.incidents.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.incidents.reference.IncidentTypeRepository;
import com.incidents.reference.LocationRepository;
import com.incidents.user.Role;
import com.incidents.user.User;
import com.incidents.user.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Shared setup for HTTP-level tests: the whole app on an in-memory database, each test rolled back.
 * Creates sup1 (supervisor), off1 (officer under sup1) and off2 (officer under sup1); "admin" comes from V2.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public abstract class IntegrationTestSupport {

    protected static final String PASSWORD = "test-pass-123";
    protected static final String ADMIN_PASSWORD = "ChangeMe!2026"; // seeded by V2

    @Autowired protected MockMvc mockMvc;
    @Autowired protected ObjectMapper objectMapper;
    @Autowired protected UserRepository userRepository;
    @Autowired protected LocationRepository locationRepository;
    @Autowired protected IncidentTypeRepository incidentTypeRepository;
    @Autowired protected PasswordEncoder passwordEncoder;

    protected User sup1;
    protected User off1;
    protected User off2;

    @org.junit.jupiter.api.BeforeEach
    protected void createPeople() {
        sup1 = userRepository.save(new User("sup1", "sup1@incidents.local", passwordEncoder.encode(PASSWORD),
                "Sam Supervisor", Role.SUPERVISOR));
        off1 = officer("off1", "Olivia Officer", sup1);
        off2 = officer("off2", "Oscar Officer", sup1);
    }

    protected User officer(String username, String fullName, User supervisor) {
        User officer = new User(username, username + "@incidents.local", passwordEncoder.encode(PASSWORD), fullName, Role.OFFICER);
        officer.setSupervisor(supervisor);
        return userRepository.save(officer);
    }

    protected User user(String username, Role role) {
        return userRepository.save(new User(username, username + "@incidents.local", passwordEncoder.encode(PASSWORD),
                "User " + username, role));
    }

    protected String bearer(String username) throws Exception {
        return bearer(username, "admin".equals(username) ? ADMIN_PASSWORD : PASSWORD);
    }

    protected String bearer(String username, String password) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + objectMapper.readTree(body).get("token").asText();
    }

    /** Submits a report as the user; returns its id. Extra fields override the defaults. */
    protected long submit(String username, String title, Object... overrides) throws Exception {
        Map<String, Object> report = new HashMap<>();
        report.put("title", title);
        report.put("description", "Details of " + title);
        report.put("severity", "MEDIUM");
        report.put("occurredAt", "2026-12-18T09:30:00");
        report.put("locationId", locationRepository.findAll().getFirst().getId());
        report.put("typeId", incidentTypeRepository.findAll().getFirst().getId());
        for (int i = 0; i + 1 < overrides.length; i += 2) {
            report.put((String) overrides[i], overrides[i + 1]);
        }
        String body = mockMvc.perform(post("/api/incidents").header("Authorization", bearer(username))
                        .contentType(MediaType.APPLICATION_JSON).content(json(report)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asLong();
    }

    protected ResultActions perform(MockHttpServletRequestBuilder request, String username, Object body) throws Exception {
        request.header("Authorization", bearer(username));
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json(body));
        }
        return mockMvc.perform(request);
    }

    protected ResultActions perform(MockHttpServletRequestBuilder request, String username) throws Exception {
        return perform(request, username, null);
    }

    protected JsonNode jsonOf(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    protected String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    /** Map.of doesn't allow null values; this does. */
    protected static Map<String, Object> mapOf(Object... keyValues) {
        Map<String, Object> map = new HashMap<>();
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }
}
