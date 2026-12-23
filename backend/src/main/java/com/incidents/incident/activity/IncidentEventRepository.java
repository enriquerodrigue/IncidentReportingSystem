package com.incidents.incident.activity;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IncidentEventRepository extends JpaRepository<IncidentEvent, Long> {

    @EntityGraph(attributePaths = "actor")
    List<IncidentEvent> findByIncident_IdOrderByCreatedAtAscIdAsc(Long incidentId);
}
