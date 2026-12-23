package com.incidents.incident;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.incidents.reference.IncidentTypeRepository;
import com.incidents.reference.LocationRepository;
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
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;

import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Who can submit, read and review reports, checked over HTTP against the real app + in-memory DB. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@RecordApplicationEvents // lets tests check which events (e.g. "email the supervisor") were published
class IncidentControllerIntegrationTest {

    private static final String PASSWORD = "test-pass-123";
    private static final String ADMIN_PASSWORD = "ChangeMe!2026"; // seeded by V2

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private LocationRepository locationRepository;
    @Autowired private IncidentTypeRepository incidentTypeRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private ApplicationEvents applicationEvents;

    private Long locationId;
    private Long typeId;

    @BeforeEach
    void setUp() {
        User super1 = userRepository.save(new User("super1", "super1@incidents.local", passwordEncoder.encode(PASSWORD),
                "Sam Supervisor", Role.SUPERVISOR));
        userRepository.save(new User("super2", "super2@incidents.local", passwordEncoder.encode(PASSWORD),
                "Sue Supervisor", Role.SUPERVISOR));
        officer("officer1", "Olivia Officer", super1);
        locationId = locationRepository.findAll().getFirst().getId(); // seeded by V4
        typeId = incidentTypeRepository.findAll().getFirst().getId();
    }

    // --- submitting ---

    @Test
    void signedOutUsersCannotSubmit() throws Exception {
        mockMvc.perform(post("/api/incidents").contentType(MediaType.APPLICATION_JSON).content(reportJson("Broken gate")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void officerCanSubmitAndGetsAReceiptWithoutTheContent() throws Exception {
        submitAs("officer1", PASSWORD, "Broken gate")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reference").value(matchesPattern("IR-\\d{6}")))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.description").doesNotExist());
    }

    @Test
    void authorComesFromTheLoginNotTheRequestBody() throws Exception {
        Map<String, Object> body = report("Spoofed author");
        body.put("reportedBy", "super1"); // ignored: not part of the request record
        String receipt = mockMvc.perform(post("/api/incidents")
                        .header("Authorization", bearer("officer1", PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long id = objectMapper.readTree(receipt).get("id").asLong();

        mockMvc.perform(get("/api/incidents/" + id).header("Authorization", bearer("super1", PASSWORD)))
                .andExpect(jsonPath("$.reportedBy.username").value("officer1"))
                .andExpect(jsonPath("$.reportedBy.fullName").value("Olivia Officer"));
    }

    @Test
    void missingFieldsAreRejected() throws Exception {
        mockMvc.perform(post("/api/incidents")
                        .header("Authorization", bearer("officer1", PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").exists())
                .andExpect(jsonPath("$.errors.description").exists())
                .andExpect(jsonPath("$.errors.locationId").exists());
    }

    @Test
    void unknownLocationIsRejected() throws Exception {
        Map<String, Object> body = report("Bad location");
        body.put("locationId", 999_999);
        mockMvc.perform(post("/api/incidents")
                        .header("Authorization", bearer("officer1", PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.locationId").value("Unknown location"));
    }

    // --- reading ---

    @Test
    void supervisorSeesReportsNewestFirstWithAuthor() throws Exception {
        submitAs("officer1", PASSWORD, "First report");
        submitAs("officer1", PASSWORD, "Second report");

        mockMvc.perform(get("/api/incidents").header("Authorization", bearer("super1", PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].title").value("Second report"))
                .andExpect(jsonPath("$.content[0].reportedBy.username").value("officer1"))
                .andExpect(jsonPath("$.content[0].location").isNotEmpty());
    }

    @Test
    void supervisorCanReadFullContent() throws Exception {
        long id = idOf(submitAs("officer1", PASSWORD, "Gate left open"));

        mockMvc.perform(get("/api/incidents/" + id).header("Authorization", bearer("super1", PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Gate left open"))
                .andExpect(jsonPath("$.description").value("Details of what happened"))
                .andExpect(jsonPath("$.reporterEmail").value("officer1@incidents.local"));
    }

    @Test
    void officerSeesOnlyTheirOwnReports() throws Exception {
        officer("officer2", "Oscar Other", userRepository.findByUsername("super1").orElseThrow());
        submitAs("officer1", PASSWORD, "Mine");
        submitAs("officer2", PASSWORD, "Someone else's");

        mockMvc.perform(get("/api/incidents/mine").header("Authorization", bearer("officer1", PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Mine"));
    }

    @Test
    void officerCanOpenOwnReportButNotOthers() throws Exception {
        officer("officer2", "Oscar Other", userRepository.findByUsername("super1").orElseThrow());
        long mine = idOf(submitAs("officer1", PASSWORD, "Mine"));
        long theirs = idOf(submitAs("officer2", PASSWORD, "Theirs"));

        mockMvc.perform(get("/api/incidents/" + mine).header("Authorization", bearer("officer1", PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Details of what happened"));
        // someone else's report looks like it doesn't exist
        mockMvc.perform(get("/api/incidents/" + theirs).header("Authorization", bearer("officer1", PASSWORD)))
                .andExpect(status().isNotFound());
    }

    @Test
    void officerCannotListEveryReport() throws Exception {
        mockMvc.perform(get("/api/incidents").header("Authorization", bearer("officer1", PASSWORD)))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanReadAllReports() throws Exception {
        long id = idOf(submitAs("officer1", PASSWORD, "Visible to admin"));

        mockMvc.perform(get("/api/incidents").header("Authorization", bearer("admin", ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Visible to admin"));
        mockMvc.perform(get("/api/incidents/" + id).header("Authorization", bearer("admin", ADMIN_PASSWORD)))
                .andExpect(status().isOk());
    }

    // --- supervisor email ---
    // The email itself is sent after the transaction commits (see SupervisorNotifierTest). These tests
    // roll back, so they check the event that triggers it instead.

    @Test
    void officerSubmissionTriggersAnEmailToTheirSupervisor() throws Exception {
        long id = idOf(submitAs("officer1", PASSWORD, "Gate open"));

        var events = applicationEvents.stream(IncidentSubmittedEvent.class).toList();
        org.assertj.core.api.Assertions.assertThat(events).hasSize(1);
        IncidentSubmittedEvent event = events.getFirst();
        org.assertj.core.api.Assertions.assertThat(event.incidentId()).isEqualTo(id);
        org.assertj.core.api.Assertions.assertThat(event.supervisorEmail()).isEqualTo("super1@incidents.local");
        org.assertj.core.api.Assertions.assertThat(event.officerName()).isEqualTo("Olivia Officer");
        org.assertj.core.api.Assertions.assertThat(event.title()).isEqualTo("Gate open");
    }

    @Test
    void supervisorSubmissionSendsNoSupervisorEmail() throws Exception {
        submitAs("super1", PASSWORD, "By a supervisor").andExpect(status().isCreated());

        org.assertj.core.api.Assertions.assertThat(applicationEvents.stream(IncidentSubmittedEvent.class)).isEmpty();
    }

    @Test
    void rejectedSubmissionSendsNoEmail() throws Exception {
        officer("loner", "Lonely Officer", null);
        submitAs("loner", PASSWORD, "No supervisor").andExpect(status().isConflict());

        org.assertj.core.api.Assertions.assertThat(applicationEvents.stream(IncidentSubmittedEvent.class)).isEmpty();
    }

    // --- admin emails ---

    @Test
    void supervisorSubmissionEmailsTheAdmins() throws Exception {
        long id = idOf(submitAs("super1", PASSWORD, "By a supervisor"));

        var events = applicationEvents.stream(AdminNotificationEvent.class).toList();
        org.assertj.core.api.Assertions.assertThat(events).hasSize(1);
        AdminNotificationEvent event = events.getFirst();
        org.assertj.core.api.Assertions.assertThat(event.reason()).isEqualTo(AdminNotificationEvent.Reason.SUBMITTED_BY_SUPERVISOR);
        org.assertj.core.api.Assertions.assertThat(event.incidentId()).isEqualTo(id);
        org.assertj.core.api.Assertions.assertThat(event.supervisorName()).isEqualTo("Sam Supervisor");
        org.assertj.core.api.Assertions.assertThat(event.recipients())
                .extracting(AdminNotificationEvent.Recipient::email)
                .containsExactly("admin@incidents.local"); // seeded by V2; the only admin
    }

    @Test
    void officerSubmissionDoesNotEmailAdmins() throws Exception {
        submitAs("officer1", PASSWORD, "Officer report").andExpect(status().isCreated());

        org.assertj.core.api.Assertions.assertThat(applicationEvents.stream(AdminNotificationEvent.class)).isEmpty();
    }

    @Test
    void supervisorReviewEmailsTheAdminsOnce() throws Exception {
        long id = idOf(submitAs("officer1", PASSWORD, "Needs review"));
        String super1 = bearer("super1", PASSWORD);

        mockMvc.perform(post("/api/incidents/" + id + "/supervisor-review").header("Authorization", super1))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/incidents/" + id + "/supervisor-review").header("Authorization", super1))
                .andExpect(status().isOk()); // repeating it changes nothing and sends nothing

        var events = applicationEvents.stream(AdminNotificationEvent.class).toList();
        org.assertj.core.api.Assertions.assertThat(events).hasSize(1);
        org.assertj.core.api.Assertions.assertThat(events.getFirst().reason()).isEqualTo(AdminNotificationEvent.Reason.SUPERVISOR_REVIEWED);
        org.assertj.core.api.Assertions.assertThat(events.getFirst().authorName()).isEqualTo("Olivia Officer");
        org.assertj.core.api.Assertions.assertThat(events.getFirst().supervisorName()).isEqualTo("Sam Supervisor");
    }

    @Test
    void adminReviewDoesNotEmailAdmins() throws Exception {
        long id = idOf(submitAs("officer1", PASSWORD, "Admin goes first"));
        mockMvc.perform(post("/api/incidents/" + id + "/review").header("Authorization", bearer("admin", ADMIN_PASSWORD)))
                .andExpect(status().isOk());

        org.assertj.core.api.Assertions.assertThat(applicationEvents.stream(AdminNotificationEvent.class)).isEmpty();
    }

    // --- two-step review ---

    @Test
    void officerWithoutSupervisorCannotSubmit() throws Exception {
        officer("loner", "Lonely Officer", null);

        submitAs("loner", PASSWORD, "No supervisor")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("assigned to a supervisor")));
    }

    @Test
    void officerReportStartsWaitingForTheirSupervisor() throws Exception {
        long id = idOf(submitAs("officer1", PASSWORD, "Needs two reviews"));

        mockMvc.perform(get("/api/incidents/" + id).header("Authorization", bearer("officer1", PASSWORD)))
                .andExpect(jsonPath("$.reviewStage").value("AWAITING_SUPERVISOR"))
                .andExpect(jsonPath("$.requiresSupervisorReview").value(true))
                .andExpect(jsonPath("$.responsibleSupervisor.username").value("super1"));
    }

    @Test
    void adminCanReviewFirstAndTheSupervisorStepIsThenNotNeeded() throws Exception {
        long id = idOf(submitAs("officer1", PASSWORD, "Admin goes first"));
        String admin = bearer("admin", ADMIN_PASSWORD);

        mockMvc.perform(post("/api/incidents/" + id + "/review").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStage").value("REVIEWED"))
                .andExpect(jsonPath("$.supervisorReviewedBy").isEmpty());

        // the supervisor can no longer review it
        mockMvc.perform(post("/api/incidents/" + id + "/supervisor-review").header("Authorization", bearer("super1", PASSWORD)))
                .andExpect(status().isConflict());

        // and it no longer shows in their queue
        mockMvc.perform(get("/api/incidents").param("review", "MY_QUEUE").header("Authorization", bearer("super1", PASSWORD)))
                .andExpect(jsonPath("$.totalElements").value(0));

        // undoing the admin review puts it back with the supervisor
        mockMvc.perform(delete("/api/incidents/" + id + "/review").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStage").value("AWAITING_SUPERVISOR"));
    }

    @Test
    void onlyTheAssignedSupervisorCanDoStepOne() throws Exception {
        long id = idOf(submitAs("officer1", PASSWORD, "Belongs to super1"));

        mockMvc.perform(post("/api/incidents/" + id + "/supervisor-review").header("Authorization", bearer("super2", PASSWORD)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/incidents/" + id + "/supervisor-review").header("Authorization", bearer("admin", ADMIN_PASSWORD)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/incidents/" + id + "/supervisor-review").header("Authorization", bearer("officer1", PASSWORD)))
                .andExpect(status().isForbidden());
    }

    @Test
    void fullTwoStepReview() throws Exception {
        long id = idOf(submitAs("officer1", PASSWORD, "Full flow"));
        String admin = bearer("admin", ADMIN_PASSWORD);
        String super1 = bearer("super1", PASSWORD);

        mockMvc.perform(post("/api/incidents/" + id + "/supervisor-review").header("Authorization", super1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStage").value("AWAITING_ADMIN"))
                .andExpect(jsonPath("$.supervisorReviewedBy.username").value("super1"));

        mockMvc.perform(post("/api/incidents/" + id + "/review").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStage").value("REVIEWED"))
                .andExpect(jsonPath("$.reviewed").value(true))
                .andExpect(jsonPath("$.reviewedBy.username").value("admin"));

        // the supervisor can't undo their step once the admin has reviewed
        mockMvc.perform(delete("/api/incidents/" + id + "/supervisor-review").header("Authorization", super1))
                .andExpect(status().isConflict());

        // the author sees the final state
        mockMvc.perform(get("/api/incidents/mine").header("Authorization", bearer("officer1", PASSWORD)))
                .andExpect(jsonPath("$.content[0].reviewStage").value("REVIEWED"));

        // admin undo puts it back to waiting for admin
        mockMvc.perform(delete("/api/incidents/" + id + "/review").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStage").value("AWAITING_ADMIN"));
    }

    @Test
    void supervisorCanUndoTheirStepBeforeAdminReview() throws Exception {
        long id = idOf(submitAs("officer1", PASSWORD, "Oops"));
        String super1 = bearer("super1", PASSWORD);
        mockMvc.perform(post("/api/incidents/" + id + "/supervisor-review").header("Authorization", super1));

        mockMvc.perform(delete("/api/incidents/" + id + "/supervisor-review").header("Authorization", super1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewStage").value("AWAITING_SUPERVISOR"));
    }

    @Test
    void supervisorReportsGoStraightToAdmin() throws Exception {
        long id = idOf(submitAs("super1", PASSWORD, "By a supervisor"));

        mockMvc.perform(post("/api/incidents/" + id + "/review").header("Authorization", bearer("admin", ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requiresSupervisorReview").value(false))
                .andExpect(jsonPath("$.reviewStage").value("REVIEWED"));
        mockMvc.perform(post("/api/incidents/" + id + "/supervisor-review").header("Authorization", bearer("super1", PASSWORD)))
                .andExpect(status().isConflict());
    }

    @Test
    void reviewFiltersFollowTheStages() throws Exception {
        long waitingForSupervisor = idOf(submitAs("officer1", PASSWORD, "Step 1 pending"));
        long readyForAdmin = idOf(submitAs("officer1", PASSWORD, "Step 2 pending"));
        String super1 = bearer("super1", PASSWORD);
        String admin = bearer("admin", ADMIN_PASSWORD);
        mockMvc.perform(post("/api/incidents/" + readyForAdmin + "/supervisor-review").header("Authorization", super1))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/incidents").param("review", "AWAITING_SUPERVISOR").header("Authorization", admin))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(waitingForSupervisor));
        mockMvc.perform(get("/api/incidents").param("review", "AWAITING_ADMIN").header("Authorization", admin))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(readyForAdmin));
        mockMvc.perform(get("/api/incidents").param("review", "MY_QUEUE").header("Authorization", super1))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(waitingForSupervisor));
        // another supervisor's queue doesn't include super1's officers
        mockMvc.perform(get("/api/incidents").param("review", "MY_QUEUE").header("Authorization", bearer("super2", PASSWORD)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void onlyAdminsCanDoStepTwo() throws Exception {
        long id = idOf(submitAs("officer1", PASSWORD, "Admin only"));

        mockMvc.perform(post("/api/incidents/" + id + "/review").header("Authorization", bearer("super1", PASSWORD)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/incidents/" + id + "/review").header("Authorization", bearer("officer1", PASSWORD)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/incidents/" + id + "/review"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void signedOutUsersCannotReadReports() throws Exception {
        mockMvc.perform(get("/api/incidents")).andExpect(status().isUnauthorized());
    }

    @Test
    void unknownReportIs404() throws Exception {
        mockMvc.perform(get("/api/incidents/999999").header("Authorization", bearer("super1", PASSWORD)))
                .andExpect(status().isNotFound());
    }

    @Test
    void dropdownListsNeedALogin() throws Exception {
        mockMvc.perform(get("/api/reference/locations")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/reference/incident-types").header("Authorization", bearer("officer1", PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(8))
                .andExpect(jsonPath("$[7].name").value("Other"));
    }

    // --- helpers ---

    private void officer(String username, String fullName, User supervisor) {
        User officer = new User(username, username + "@incidents.local", passwordEncoder.encode(PASSWORD), fullName, Role.OFFICER);
        officer.setSupervisor(supervisor);
        userRepository.save(officer);
    }

    private Map<String, Object> report(String title) {
        Map<String, Object> body = new HashMap<>();
        body.put("title", title);
        body.put("description", "Details of what happened");
        body.put("severity", "MEDIUM");
        body.put("occurredAt", "2026-12-18T09:30:00");
        body.put("locationId", locationId);
        body.put("typeId", typeId);
        return body;
    }

    private String reportJson(String title) throws Exception {
        return objectMapper.writeValueAsString(report(title));
    }

    private ResultActions submitAs(String username, String password, String title) throws Exception {
        return mockMvc.perform(post("/api/incidents")
                .header("Authorization", bearer(username, password))
                .contentType(MediaType.APPLICATION_JSON)
                .content(reportJson(title)));
    }

    private long idOf(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString()).get("id").asLong();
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
