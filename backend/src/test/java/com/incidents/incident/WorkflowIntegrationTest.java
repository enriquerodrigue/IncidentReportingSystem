package com.incidents.incident;

import com.incidents.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Status, assignment, comments and the timeline. */
class WorkflowIntegrationTest extends IntegrationTestSupport {

    @Test
    void supervisorAssignsAndTheAssigneeCanSeeStartAndResolve() throws Exception {
        long id = submit("off1", "Broken lock");

        perform(put("/api/incidents/" + id + "/assignee"), "sup1", mapOf("assigneeId", off2.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedTo.username").value("off2"));

        // off2 didn't write it, but it's assigned to them now
        perform(get("/api/incidents/" + id), "off2").andExpect(status().isOk());
        perform(get("/api/incidents/assigned"), "off2")
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].assignedTo.username").value("off2"));

        perform(post("/api/incidents/" + id + "/status"), "off2", mapOf("status", "IN_PROGRESS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        perform(post("/api/incidents/" + id + "/status"), "off2", mapOf("status", "RESOLVED", "resolution", "Lock replaced"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolution").value("Lock replaced"))
                .andExpect(jsonPath("$.resolvedAt").isNotEmpty());

        // only supervisors/admins close
        perform(post("/api/incidents/" + id + "/status"), "off2", mapOf("status", "CLOSED"))
                .andExpect(status().isForbidden());
        perform(post("/api/incidents/" + id + "/status"), "sup1", mapOf("status", "CLOSED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));
        perform(post("/api/incidents/" + id + "/status"), "admin", mapOf("status", "OPEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.resolvedAt").isEmpty());
    }

    @Test
    void authorWhoIsNotTheAssigneeCannotChangeStatus() throws Exception {
        long id = submit("off1", "Mine but not assigned");

        perform(post("/api/incidents/" + id + "/status"), "off1", mapOf("status", "IN_PROGRESS"))
                .andExpect(status().isForbidden());
    }

    @Test
    void resolvingNeedsNotesAndInvalidMovesAreRejected() throws Exception {
        long id = submit("off1", "Rules");

        perform(post("/api/incidents/" + id + "/status"), "sup1", mapOf("status", "RESOLVED"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.resolution").exists());
        perform(post("/api/incidents/" + id + "/status"), "sup1", mapOf("status", "CLOSED"))
                .andExpect(status().isConflict());
    }

    @Test
    void onlySupervisorsAndAdminsAssign() throws Exception {
        long id = submit("off1", "Assign me");

        perform(put("/api/incidents/" + id + "/assignee"), "off1", mapOf("assigneeId", off2.getId()))
                .andExpect(status().isForbidden());

        off2.setActive(false);
        userRepository.save(off2);
        perform(put("/api/incidents/" + id + "/assignee"), "admin", mapOf("assigneeId", off2.getId()))
                .andExpect(status().isBadRequest());

        perform(put("/api/incidents/" + id + "/assignee"), "admin", mapOf("assigneeId", sup1.getId()))
                .andExpect(status().isOk());
        perform(put("/api/incidents/" + id + "/assignee"), "admin", mapOf("assigneeId", null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedTo").isEmpty());
    }

    @Test
    void commentsAreLimitedToPeopleWhoCanSeeTheReport() throws Exception {
        long id = submit("off1", "Talk about it");

        perform(post("/api/incidents/" + id + "/comments"), "off1", mapOf("body", "Photos are on the shared drive"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("COMMENT"))
                .andExpect(jsonPath("$.actor.username").value("off1"));
        perform(post("/api/incidents/" + id + "/comments"), "sup1", mapOf("body", "Thanks"))
                .andExpect(status().isCreated());

        // off2 didn't write it and isn't assigned: it doesn't exist for them
        perform(post("/api/incidents/" + id + "/comments"), "off2", mapOf("body", "Hi"))
                .andExpect(status().isNotFound());
        perform(post("/api/incidents/" + id + "/comments"), "off1", mapOf("body", " "))
                .andExpect(status().isBadRequest());
    }

    @Test
    void timelineShowsEverythingInOrder() throws Exception {
        long id = submit("off1", "Full history");
        perform(post("/api/incidents/" + id + "/supervisor-review"), "sup1").andExpect(status().isOk());
        perform(put("/api/incidents/" + id + "/assignee"), "sup1", mapOf("assigneeId", off2.getId())).andExpect(status().isOk());
        perform(post("/api/incidents/" + id + "/comments"), "off2", mapOf("body", "On it")).andExpect(status().isCreated());
        perform(post("/api/incidents/" + id + "/status"), "off2", mapOf("status", "IN_PROGRESS")).andExpect(status().isOk());
        perform(post("/api/incidents/" + id + "/review"), "admin").andExpect(status().isOk());

        var items = jsonOf(perform(get("/api/incidents/" + id + "/activity"), "off1").andExpect(status().isOk()));
        assertThat(items).hasSize(6);
        assertThat(items.get(0).get("type").asText()).isEqualTo("SUBMITTED");
        assertThat(items.get(1).get("type").asText()).isEqualTo("SUPERVISOR_REVIEWED");
        assertThat(items.get(2).get("type").asText()).isEqualTo("ASSIGNED");
        assertThat(items.get(2).get("detail").asText()).isEqualTo("Oscar Officer");
        assertThat(items.get(3).get("kind").asText()).isEqualTo("COMMENT");
        assertThat(items.get(3).get("body").asText()).isEqualTo("On it");
        assertThat(items.get(4).get("detail").asText()).isEqualTo("IN_PROGRESS");
        assertThat(items.get(5).get("type").asText()).isEqualTo("ADMIN_REVIEWED");

        perform(get("/api/incidents/" + id + "/activity"), "sup1").andExpect(status().isOk());
    }

    @Test
    void outsidersCannotReadTheTimeline() throws Exception {
        long id = submit("off1", "Private");
        perform(get("/api/incidents/" + id + "/activity"), "off2").andExpect(status().isNotFound());
    }
}
