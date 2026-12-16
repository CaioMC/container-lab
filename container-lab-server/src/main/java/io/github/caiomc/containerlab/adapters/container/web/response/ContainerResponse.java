package io.github.caiomc.containerlab.adapters.container.web.response;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ContainerResponse(
        String containerId,
        String deployment,
        String status,
        Instant createdAt,
        Instant lastActivityAt,
        Instant expiresAt,
        int executions,
        int reuses,
        String lostReason
) {
}
