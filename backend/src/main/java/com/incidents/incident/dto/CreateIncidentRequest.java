package com.incidents.incident.dto;

import com.incidents.incident.Severity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/** Body of POST /api/incidents. Who wrote it comes from the login token, never from the body. */
public record CreateIncidentRequest(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 5000) String description,
        @NotNull Severity severity,
        @NotNull LocalDateTime occurredAt,
        @NotNull Long locationId,
        @NotNull Long typeId
) {}
