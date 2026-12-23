package com.incidents.incident;

import com.incidents.reference.IncidentType;
import com.incidents.reference.Location;
import com.incidents.support.IntegrationTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Filters and search on the reports lists. */
class SearchIntegrationTest extends IntegrationTestSupport {

    private long gate;
    private long laptop;
    private long spill;

    @BeforeEach
    void reports() throws Exception {
        List<Location> locations = locationRepository.findAll();
        List<IncidentType> types = incidentTypeRepository.findAll();
        gate = submit("off1", "Side gate open", "severity", "HIGH", "occurredAt", "2026-12-01T09:00:00",
                "locationId", locations.get(0).getId(), "typeId", types.get(0).getId());
        laptop = submit("off2", "Laptop missing", "severity", "LOW", "occurredAt", "2026-12-10T14:00:00",
                "locationId", locations.get(1).getId(), "typeId", types.get(1).getId(),
                "description", "Grey ThinkPad taken from desk 4");
        spill = submit("sup1", "Oil spill", "severity", "HIGH", "occurredAt", "2026-12-15T22:00:00",
                "locationId", locations.get(1).getId(), "typeId", types.get(0).getId());
        perform(post("/api/incidents/" + spill + "/status"), "sup1", mapOf("status", "IN_PROGRESS"))
                .andExpect(status().isOk());
    }

    @Test
    void filterBySeverity() throws Exception {
        perform(get("/api/incidents").param("severity", "HIGH"), "admin")
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void filterByStatus() throws Exception {
        perform(get("/api/incidents").param("status", "IN_PROGRESS"), "admin")
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(spill));
    }

    @Test
    void filterByLocationAndType() throws Exception {
        Long secondLocation = locationRepository.findAll().get(1).getId();
        Long firstType = incidentTypeRepository.findAll().get(0).getId();
        perform(get("/api/incidents").param("locationId", secondLocation.toString())
                .param("typeId", firstType.toString()), "admin")
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(spill));
    }

    @Test
    void filterByDateRangeIsInclusive() throws Exception {
        perform(get("/api/incidents").param("from", "2026-12-10").param("to", "2026-12-15"), "admin")
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void searchMatchesTitleOrDescriptionIgnoringCase() throws Exception {
        perform(get("/api/incidents").param("q", "thinkpad"), "admin")
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(laptop));
        perform(get("/api/incidents").param("q", "GATE"), "admin")
                .andExpect(jsonPath("$.content[0].id").value(gate));
    }

    @Test
    void searchByReference() throws Exception {
        perform(get("/api/incidents").param("q", "IR-%06d".formatted(laptop)), "admin")
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(laptop));
    }

    @Test
    void myReportsCanBeFilteredToo() throws Exception {
        perform(get("/api/incidents/mine").param("severity", "LOW"), "off1")
                .andExpect(jsonPath("$.totalElements").value(0));
        perform(get("/api/incidents/mine").param("severity", "HIGH"), "off1")
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void filtersCombineWithReviewStage() throws Exception {
        perform(get("/api/incidents").param("review", "AWAITING_ADMIN").param("severity", "HIGH"), "admin")
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(spill));
    }
}
