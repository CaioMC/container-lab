package io.github.caiomc.containerlab.adapters.conversation.persistence;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Repository;

import io.github.caiomc.containerlab.core.conversation.domain.model.Conversation;
import io.github.caiomc.containerlab.core.conversation.port.repository.ConversationRepository;

@Repository
public class InMemoryConversationRepository implements ConversationRepository {

    private final Map<UUID, Conversation> conversations = new ConcurrentHashMap<>();

    @Override
    public void save(Conversation conversation) {
        this.conversations.put(conversation.id(), conversation);
    }

    @Override
    public Optional<Conversation> find(UUID id) {
        return Optional.ofNullable(this.conversations.get(id));
    }

    @Override
    public List<Conversation> findAll() {
        return this.conversations.values()
                .stream()
                .sorted(Comparator.comparing(Conversation::createdAt).reversed())
                .toList();
    }
}
