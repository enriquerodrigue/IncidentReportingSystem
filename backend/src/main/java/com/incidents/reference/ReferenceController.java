package com.incidents.reference;

import com.incidents.common.DuplicateResourceException;
import com.incidents.common.ResourceNotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.function.Predicate;

/**
 * Locations and incident types.
 *   GET  /api/reference/locations | /incident-types           any signed-in user; active only
 *        ?includeInactive=true                                admins: retired ones too (for the admin page)
 *   POST /api/reference/locations | /incident-types           ADMIN: add
 *   PUT  /api/reference/locations/{id} | /incident-types/{id} ADMIN: edit, or retire/restore with "active"
 * Nothing is deleted: retiring keeps old reports' values intact.
 */
@RestController
@RequestMapping("/api/reference")
public class ReferenceController {

    public record LocationOption(Long id, String name, String building, String floor, boolean active) {
        static LocationOption from(Location l) {
            return new LocationOption(l.getId(), l.getName(), l.getBuilding(), l.getFloor(), l.isActive());
        }
    }

    public record IncidentTypeOption(Long id, String name, String description, boolean active) {
        static IncidentTypeOption from(IncidentType t) {
            return new IncidentTypeOption(t.getId(), t.getName(), t.getDescription(), t.isActive());
        }
    }

    public record LocationRequest(@NotBlank @Size(max = 100) String name,
                                  @Size(max = 100) String building,
                                  @Size(max = 20) String floor,
                                  Boolean active) {}

    public record IncidentTypeRequest(@NotBlank @Size(max = 100) String name,
                                      @Size(max = 255) String description,
                                      Boolean active) {}

    private final LocationRepository locationRepository;
    private final IncidentTypeRepository incidentTypeRepository;

    public ReferenceController(LocationRepository locationRepository, IncidentTypeRepository incidentTypeRepository) {
        this.locationRepository = locationRepository;
        this.incidentTypeRepository = incidentTypeRepository;
    }

    @GetMapping("/locations")
    @Transactional(readOnly = true)
    public List<LocationOption> locations(@RequestParam(defaultValue = "false") boolean includeInactive,
                                          Authentication auth) {
        Predicate<Location> show = includeInactive && isAdmin(auth) ? l -> true : Location::isActive;
        return locationRepository.findAll(Sort.by("name")).stream().filter(show).map(LocationOption::from).toList();
    }

    @GetMapping("/incident-types")
    @Transactional(readOnly = true)
    public List<IncidentTypeOption> incidentTypes(@RequestParam(defaultValue = "false") boolean includeInactive,
                                                  Authentication auth) {
        Predicate<IncidentType> show = includeInactive && isAdmin(auth) ? t -> true : IncidentType::isActive;
        // keep "Other" last so the list reads naturally
        return incidentTypeRepository.findAll(Sort.by("name")).stream()
                .filter(show)
                .sorted((a, b) -> Boolean.compare("Other".equals(a.getName()), "Other".equals(b.getName())))
                .map(IncidentTypeOption::from)
                .toList();
    }

    @PostMapping("/locations")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public LocationOption addLocation(@Valid @RequestBody LocationRequest request) {
        String name = request.name().trim();
        if (locationRepository.existsByNameIgnoreCase(name)) {
            throw new DuplicateResourceException("A location called \"" + name + "\" already exists");
        }
        return LocationOption.from(locationRepository.save(new Location(name, blankToNull(request.building()), blankToNull(request.floor()))));
    }

    @PutMapping("/locations/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public LocationOption updateLocation(@PathVariable Long id, @Valid @RequestBody LocationRequest request) {
        Location location = locationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Location not found"));
        String name = request.name().trim();
        if (locationRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new DuplicateResourceException("A location called \"" + name + "\" already exists");
        }
        location.update(name, blankToNull(request.building()), blankToNull(request.floor()));
        if (request.active() != null) {
            location.setActive(request.active());
        }
        return LocationOption.from(location);
    }

    @PostMapping("/incident-types")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public IncidentTypeOption addIncidentType(@Valid @RequestBody IncidentTypeRequest request) {
        String name = request.name().trim();
        if (incidentTypeRepository.existsByNameIgnoreCase(name)) {
            throw new DuplicateResourceException("An incident type called \"" + name + "\" already exists");
        }
        return IncidentTypeOption.from(incidentTypeRepository.save(new IncidentType(name, blankToNull(request.description()))));
    }

    @PutMapping("/incident-types/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public IncidentTypeOption updateIncidentType(@PathVariable Long id, @Valid @RequestBody IncidentTypeRequest request) {
        IncidentType type = incidentTypeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Incident type not found"));
        String name = request.name().trim();
        if (incidentTypeRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new DuplicateResourceException("An incident type called \"" + name + "\" already exists");
        }
        type.update(name, blankToNull(request.description()));
        if (request.active() != null) {
            type.setActive(request.active());
        }
        return IncidentTypeOption.from(type);
    }

    private static boolean isAdmin(Authentication auth) {
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
