package io.github.caiomc.containerlab.core.conversation.domain.model;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Evento gravado: {@code seq} cresce de 1 em 1 dentro da conversa e é o que o cliente manda em
 * {@code lastSeq} para receber só o que faltou.
 *
 * @param turnId nulo em eventos fora de turno (expiração de container)
 */
public record ConversationEvent(
        long seq,
        UUID conversationId,
        UUID turnId,
        EventType type,
        Instant at,
        Map<String, Object> payload
) {

    public ConversationEvent {
        payload = Map.copyOf(payload);
    }
}
