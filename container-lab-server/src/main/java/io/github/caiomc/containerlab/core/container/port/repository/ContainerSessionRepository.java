package io.github.caiomc.containerlab.core.container.port.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import io.github.caiomc.containerlab.core.container.domain.model.ContainerSession;

public interface ContainerSessionRepository {

    void save(ContainerSession session);

    Optional<ContainerSession> find(String containerId);

    /** Do mais antigo para o mais recente. */
    List<ContainerSession> findByConversation(UUID conversationId);

    List<ContainerSession> findActive();
}
