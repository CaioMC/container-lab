package io.github.caiomc.containerlab.core.container.usecase;

import java.util.UUID;

import io.github.caiomc.containerlab.core.container.usecase.result.ContainerPanel;

public interface ListContainersUseCase {

    /** Containers da conversa, do mais antigo para o mais recente. */
    ContainerPanel list(UUID conversationId);
}
