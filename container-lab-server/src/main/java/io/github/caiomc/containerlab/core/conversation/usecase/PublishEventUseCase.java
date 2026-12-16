package io.github.caiomc.containerlab.core.conversation.usecase;

import java.util.Map;
import java.util.UUID;

import io.github.caiomc.containerlab.core.conversation.domain.model.ConversationEvent;
import io.github.caiomc.containerlab.core.conversation.domain.model.EventType;

public interface PublishEventUseCase {

    /** Grava o evento (ganha {@code seq}) e entrega a quem acompanha a conversa. */
    ConversationEvent publish(
            UUID conversationId,
            UUID turnId,
            EventType type,
            Map<String, Object> payload
    );
}
