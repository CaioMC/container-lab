package io.github.caiomc.containerlab.core.conversation.port.event;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import io.github.caiomc.containerlab.core.conversation.domain.model.ConversationEvent;
import io.github.caiomc.containerlab.core.conversation.domain.model.EventType;

public interface EventStorePort {

    /** Grava o evento com o próximo {@code seq} da conversa. */
    ConversationEvent append(
            UUID conversationId,
            UUID turnId,
            EventType type,
            Map<String, Object> payload,
            Instant at
    );

    /** Eventos com {@code seq > afterSeq}, em ordem. */
    List<ConversationEvent> findAfter(
            UUID conversationId,
            long afterSeq
    );
}
