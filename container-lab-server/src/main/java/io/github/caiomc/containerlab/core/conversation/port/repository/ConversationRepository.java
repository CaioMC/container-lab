package io.github.caiomc.containerlab.core.conversation.port.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import io.github.caiomc.containerlab.core.conversation.domain.model.Conversation;

public interface ConversationRepository {

    void save(Conversation conversation);

    Optional<Conversation> find(UUID id);

    /** Da mais recente para a mais antiga. */
    List<Conversation> findAll();
}
