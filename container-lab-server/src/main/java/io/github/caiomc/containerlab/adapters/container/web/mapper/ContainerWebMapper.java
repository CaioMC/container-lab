package io.github.caiomc.containerlab.adapters.container.web.mapper;

import org.springframework.stereotype.Component;

import io.github.caiomc.containerlab.adapters.container.web.response.ContainerPanelResponse;
import io.github.caiomc.containerlab.adapters.container.web.response.ContainerResponse;
import io.github.caiomc.containerlab.core.container.domain.model.ContainerSession;
import io.github.caiomc.containerlab.core.container.usecase.result.ContainerPanel;

@Component
public class ContainerWebMapper {

    public ContainerPanelResponse toResponse(ContainerPanel panel) {
        return new ContainerPanelResponse(
                panel.idleTimeout().toSeconds(),
                panel.sessionPriceUsd(),
                panel.pinDeployment(),
                panel.containers().stream().map(this::toResponse).toList()
        );
    }

    public ContainerResponse toResponse(ContainerSession session) {
        return new ContainerResponse(
                session.containerId(),
                session.deployment(),
                session.status().name(),
                session.createdAt(),
                session.lastActivityAt(),
                session.expiresAt(),
                session.executions(),
                session.reuses(),
                session.lostReason()
        );
    }
}
