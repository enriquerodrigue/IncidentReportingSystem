package com.incidents.incident;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Lists are built from IncidentSpecs (scope + filters). @EntityGraph loads the related location, type and
 * people in the same query (otherwise each row of a page would trigger extra queries).
 */
public interface IncidentRepository extends JpaRepository<Incident, Long>, JpaSpecificationExecutor<Incident> {

    @Override
    @EntityGraph(attributePaths = {"location", "type", "reportedBy", "reportedBy.supervisor", "assignedTo",
            "supervisorReviewedBy", "reviewedBy"})
    Page<Incident> findAll(Specification<Incident> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"location", "type", "reportedBy", "reportedBy.supervisor", "assignedTo",
            "supervisorReviewedBy", "reviewedBy"})
    Optional<Incident> findWithDetailsById(Long id);

    /** Raw rows for the dashboard: [occurredAt, location name, type name, severity, status] in a date range. */
    @Query("select i.occurredAt, l.name, t.name, i.severity, i.status from Incident i "
            + "join i.location l join i.type t where i.occurredAt >= :from and i.occurredAt < :to")
    List<Object[]> findStatsRows(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
