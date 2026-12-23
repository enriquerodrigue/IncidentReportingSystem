package com.incidents.reference;

import com.incidents.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.HashMap;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Admins manage locations and incident types; retiring hides them from new reports. */
class ReferenceAdminIntegrationTest extends IntegrationTestSupport {

    @Test
    void adminAddsALocationAndDuplicatesAreRejected() throws Exception {
        perform(post("/api/reference/locations"), "admin", Map.of("name", "Roof Access", "building", "Building A", "floor", "R"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Roof Access"))
                .andExpect(jsonPath("$.active").value(true));
        perform(post("/api/reference/locations"), "admin", Map.of("name", "roof access"))
                .andExpect(status().isConflict());
    }

    @Test
    void onlyAdminsEditReferenceData() throws Exception {
        perform(post("/api/reference/locations"), "sup1", Map.of("name", "Nope")).andExpect(status().isForbidden());
        perform(post("/api/reference/incident-types"), "off1", Map.of("name", "Nope")).andExpect(status().isForbidden());
    }

    @Test
    void retiredLocationsDisappearFromTheFormButAdminsStillSeeThem() throws Exception {
        Location lobby = locationRepository.findAll().stream().filter(l -> l.getName().equals("Lobby")).findFirst().orElseThrow();
        Map<String, Object> body = new HashMap<>(Map.of("name", "Lobby", "active", false));

        perform(put("/api/reference/locations/" + lobby.getId()), "admin", body)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        perform(get("/api/reference/locations"), "off1")
                .andExpect(jsonPath("$[?(@.name=='Lobby')]").doesNotExist());
        perform(get("/api/reference/locations").param("includeInactive", "true"), "off1") // ignored for non-admins
                .andExpect(jsonPath("$[?(@.name=='Lobby')]").doesNotExist());
        perform(get("/api/reference/locations").param("includeInactive", "true"), "admin")
                .andExpect(jsonPath("$[?(@.name=='Lobby')].active").value(false));

        // and it can't be used for a new report
        Map<String, Object> report = Map.of("title", "x", "description", "y", "severity", "LOW",
                "occurredAt", "2026-12-18T09:00:00", "locationId", lobby.getId(),
                "typeId", incidentTypeRepository.findAll().getFirst().getId());
        mockMvc.perform(post("/api/incidents").header("Authorization", bearer("off1"))
                        .contentType(MediaType.APPLICATION_JSON).content(json(report)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.locationId").exists());
    }

    @Test
    void adminRenamesAnIncidentType() throws Exception {
        IncidentType theft = incidentTypeRepository.findAll().stream().filter(t -> t.getName().equals("Theft")).findFirst().orElseThrow();

        perform(put("/api/reference/incident-types/" + theft.getId()), "admin",
                Map.of("name", "Theft / Loss", "description", "Property stolen, lost or missing"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Theft / Loss"))
                .andExpect(jsonPath("$.active").value(true));
    }
}
