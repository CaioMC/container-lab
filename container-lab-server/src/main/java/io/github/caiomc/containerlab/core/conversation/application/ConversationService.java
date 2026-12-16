package io.github.caiomc.containerlab.core.conversation.application;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import io.github.caiomc.containerlab.core.conversation.domain.exception.ConversationNotFoundException;
import io.github.caiomc.containerlab.core.conversation.domain.model.Conversation;
import io.github.caiomc.containerlab.core.conversation.port.repository.ConversationRepository;
import io.github.caiomc.containerlab.core.conversation.usecase.CreateConversationUseCase;
import io.github.caiomc.containerlab.core.conversation.usecase.ListConversationsUseCase;

@Service
public class ConversationService implements CreateConversationUseCase, ListConversationsUseCase {

    private final ConversationRepository conversations;

    private final Clock clock;

    public ConversationService(
            ConversationRepository conversations,
            Clock clock
    ) {
        this.conversations = conversations;
        this.clock = clock;
    }

    @Override
    public Conversation create() {
        Conversation conversation = Conversation.create(this.clock.instant());

        this.conversations.save(conversation);

        return conversation;
    }

    @Override
    public List<Conversation> list() {
        return this.conversations.findAll();
    }

    public Conversation require(UUID id) {
        return this.conversations.find(id).orElseThrow(() -> new ConversationNotFoundException(id));
    }
}
