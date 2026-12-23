package com.incidents.reference;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A category of incident, e.g. Theft or Trespassing (incident_types table, seeded in V4). */
@Entity
@Table(name = "incident_types")
public class IncidentType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String name;

    @Column(length = 255)
    private String description;

    /** Retired locations/types stay on old reports but aren't offered for new ones. */
    @Column(nullable = false)
    private boolean active = true;

    protected IncidentType() {
    }

    public IncidentType(String name, String description) {
        this.name = name;
        this.description = description;
    }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }

    public void update(String name, String description) {
        this.name = name;
        this.description = description;
    }
}
