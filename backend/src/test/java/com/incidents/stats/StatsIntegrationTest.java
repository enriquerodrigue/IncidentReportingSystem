package com.incidents.stats;

import com.incidents.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StatsIntegrationTest extends IntegrationTestSupport {

    @Test
    void dashboardCountsIncidentsInTheRange() throws Exception {
        submit("off1", "Morning", "occurredAt", "2026-12-01T09:15:00", "severity", "HIGH");
        submit("off1", "Also morning", "occurredAt", "2026-12-01T09:45:00", "severity", "LOW");
        submit("off2", "Night", "occurredAt", "2026-12-03T22:00:00", "severity", "HIGH");
        submit("off2", "Outside range", "occurredAt", "2026-11-01T10:00:00");

        perform(get("/api/stats/dashboard").param("from", "2026-12-01").param("to", "2026-12-03"), "sup1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.byHourOfDay.length()").value(24))
                .andExpect(jsonPath("$.byHourOfDay[9].count").value(2))
                .andExpect(jsonPath("$.byHourOfDay[22].count").value(1))
                .andExpect(jsonPath("$.byDay.length()").value(3))
                .andExpect(jsonPath("$.byDay[0].label").value("2026-12-01"))
                .andExpect(jsonPath("$.byDay[0].count").value(2))
                .andExpect(jsonPath("$.bySeverity[?(@.label=='HIGH')].count").value(2))
                .andExpect(jsonPath("$.byLocation[0].count").value(3))
                .andExpect(jsonPath("$.awaitingSupervisor").value(4)) // queue counts ignore the date range
                .andExpect(jsonPath("$.openWork").value(4));
    }

    @Test
    void officersCannotSeeTheDashboard() throws Exception {
        perform(get("/api/stats/dashboard"), "off1").andExpect(status().isForbidden());
    }

    @Test
    void myStatsForAnOfficerAndASupervisor() throws Exception {
        long reviewed = submit("off1", "One");
        long assigned = submit("off2", "Two");
        perform(post("/api/incidents/" + reviewed + "/review"), "admin").andExpect(status().isOk());
        perform(put("/api/incidents/" + assigned + "/assignee"), "sup1", mapOf("assigneeId", off1.getId()))
                .andExpect(status().isOk());

        perform(get("/api/stats/me"), "off1")
                .andExpect(jsonPath("$.submitted").value(1))
                .andExpect(jsonPath("$.reviewed").value(1))
                .andExpect(jsonPath("$.awaitingReview").value(0))
                .andExpect(jsonPath("$.assignedOpen").value(1));
        perform(get("/api/stats/me"), "sup1")
                .andExpect(jsonPath("$.supervisorQueue").value(1)); // "Two" still waits for sup1
    }
}
