package io.github.caiomc.containerlab.adapters.conversation.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.stereotype.Repository;

import io.github.caiomc.containerlab.core.conversation.domain.model.ConversationEvent;
import io.github.caiomc.containerlab.core.conversation.domain.model.EventType;
import io.github.caiomc.containerlab.core.conversation.port.event.EventStorePort;

/**
 * Event Store na memória: uma lista por conversa, {@code seq} = posição + 1. O hub já serializa a
 * escrita por conversa.
 */
@Repository
public class InMemoryEventStore implements EventStorePort {

    private final Map<UUID, List<ConversationEvent>> events = new ConcurrentHashMap<>();

    @Override
    public ConversationEvent append(
            UUID conversationId,
            UUID turnId,
            EventType type,
            Map<String, Object> payload,
            Instant at
    ) {
        List<ConversationEvent> list = this.events.computeIfAbsent(conversationId, key -> new CopyOnWriteArrayList<>());

        synchronized (list) {
            ConversationEvent event = new ConversationEvent(
                    list.size() + 1L,
                    conversationId,
                    turnId,
                    type,
                    at,
                    payload
            );

            list.add(event);

            return event;
        }
    }

    @Override
    public List<ConversationEvent> findAfter(
            UUID conversationId,
            long afterSeq
    ) {
        List<ConversationEvent> list = this.events.getOrDefault(conversationId, List.of());

        return list.stream().filter(event -> event.seq() > afterSeq).toList();
    }
}
