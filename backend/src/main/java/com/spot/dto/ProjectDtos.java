package com.spot.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class ProjectDtos {
    private ProjectDtos() {}

    public record ProjectRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 1024) String targetUrl,
            @Size(max = 2000) String description,
            Boolean allowLocalUrl
    ) {}

    public record ProjectResponse(
            UUID id,
            String name,
            String targetUrl,
            String description,
            boolean allowLocalUrl,
            long scanCount,
            Integer lastHealthScore,
            String lastScanStatus,
            Instant lastScanAt,
            Instant createdAt,
            Instant updatedAt
    ) {}
}
