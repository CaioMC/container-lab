package io.github.caiomc.containerlab.core.container.application;

import java.util.UUID;

import org.springframework.stereotype.Service;

import io.github.caiomc.containerlab.core.container.port.repository.ContainerSessionRepository;
import io.github.caiomc.containerlab.core.container.usecase.ListContainersUseCase;
import io.github.caiomc.containerlab.core.container.usecase.result.ContainerPanel;

@Service
public class ContainerQueryService implements ListContainersUseCase {

    private final ContainerSessionRepository sessions;

    private final ContainerSettings settings;

    public ContainerQueryService(
            ContainerSessionRepository sessions,
            ContainerSettings settings
    ) {
        this.sessions = sessions;
        this.settings = settings;
    }

    @Override
    public ContainerPanel list(UUID conversationId) {
        return new ContainerPanel(
                this.sessions.findByConversation(conversationId),
                this.settings.idleTimeout(),
                this.settings.sessionPriceUsd(),
                this.settings.pinDeployment()
        );
    }
}
