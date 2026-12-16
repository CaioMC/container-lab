package io.github.caiomc.containerlab.adapters.container.persistence;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Repository;

import io.github.caiomc.containerlab.core.container.domain.model.ContainerSession;
import io.github.caiomc.containerlab.core.container.port.repository.ContainerSessionRepository;

/**
 * Containers na memória: o laboratório não tem banco e um container morre em 20 min de qualquer jeito.
 */
@Repository
public class InMemoryContainerSessionRepository implements ContainerSessionRepository {

    private final Map<String, ContainerSession> sessions = new ConcurrentHashMap<>();

    @Override
    public void save(ContainerSession session) {
        this.sessions.put(session.containerId(), session);
    }

    @Override
    public Optional<ContainerSession> find(String containerId) {
        return Optional.ofNullable(this.sessions.get(containerId));
    }

    @Override
    public List<ContainerSession> findByConversation(UUID conversationId) {
        return this.sessions.values()
                .stream()
                .filter(session -> session.conversationId().equals(conversationId))
                .sorted(Comparator.comparing(ContainerSession::createdAt))
                .toList();
    }

    @Override
    public List<ContainerSession> findActive() {
        return this.sessions.values()
                .stream()
                .filter(session -> session.status().isActive())
                .toList();
    }
}
