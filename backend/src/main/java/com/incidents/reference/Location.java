package com.incidents.reference;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A place on site where incidents happen (locations table, seeded in V4). */
@Entity
@Table(name = "locations")
public class Location {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String name;

    @Column(length = 100)
    private String building;

    @Column(length = 20)
    private String floor;

    /** Retired locations/types stay on old reports but aren't offered for new ones. */
    @Column(nullable = false)
    private boolean active = true;

    protected Location() {
    }

    public Location(String name, String building, String floor) {
        this.name = name;
        this.building = building;
        this.floor = floor;
    }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getBuilding() { return building; }
    public String getFloor() { return floor; }

    public void update(String name, String building, String floor) {
        this.name = name;
        this.building = building;
        this.floor = floor;
    }
}
