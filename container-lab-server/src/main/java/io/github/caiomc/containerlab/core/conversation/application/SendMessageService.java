package io.github.caiomc.containerlab.core.conversation.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import io.github.caiomc.containerlab.core.conversation.domain.exception.TurnInProgressException;
import io.github.caiomc.containerlab.core.conversation.domain.model.ChatMessage;
import io.github.caiomc.containerlab.core.conversation.domain.model.Conversation;
import io.github.caiomc.containerlab.core.conversation.domain.model.ConversationEvent;
import io.github.caiomc.containerlab.core.conversation.domain.model.EventType;
import io.github.caiomc.containerlab.core.conversation.domain.policy.Payloads;
import io.github.caiomc.containerlab.core.conversation.port.event.EventStorePort;
import io.github.caiomc.containerlab.core.conversation.port.repository.ConversationRepository;
import io.github.caiomc.containerlab.core.conversation.usecase.PublishEventUseCase;
import io.github.caiomc.containerlab.core.conversation.usecase.SendMessageUseCase;
import io.github.caiomc.containerlab.core.conversation.usecase.command.SendMessageCommand;

/**
 * Recebe a mensagem, monta o histórico a partir dos eventos e entrega o turno ao {@link TurnRunner}
 * numa thread virtual. Uma conversa roda um turno por vez.
 */
@Service
public class SendMessageService implements SendMessageUseCase {

    private final ConversationService conversations;
    private final ConversationRepository repository;
    private final EventStorePort store;
    private final PublishEventUseCase events;
    private final TurnRunner runner;

    private final ConversationSettings settings;
    private final Executor executor;

    private final Set<UUID> running = ConcurrentHashMap.newKeySet();

    public SendMessageService(
            ConversationService conversations,
            ConversationRepository repository,
            EventStorePort store,
            PublishEventUseCase events,
            TurnRunner runner,
            ConversationSettings settings,
            @Qualifier("turnExecutor") Executor executor
    ) {
        this.conversations = conversations;
        this.repository = repository;
        this.store = store;
        this.events = events;
        this.runner = runner;
        this.settings = settings;
        this.executor = executor;
    }

    @Override
    public UUID send(SendMessageCommand command) {
        Conversation conversation = this.conversations.require(command.conversationId());
        UUID id = conversation.id();

        if (!this.running.add(id)) {
            throw new TurnInProgressException(id);
        }

        try {
            UUID turnId = UUID.randomUUID();
            List<ChatMessage> history = this.history(id);

            this.repository.save(conversation.titledBy(command.text()));
            this.events.publish(
                    id,
                    turnId,
                    EventType.USER_MESSAGE,
                    Payloads.of(
                            "text", command.text(),
                            "pinDeployment", command.pinDeployment()
                    )
            );
            this.events.publish(id, turnId, EventType.TURN_STARTED, Payloads.of());

            TurnRequest request = new TurnRequest(
                    id,
                    turnId,
                    command.text(),
                    command.pinDeployment(),
                    history
            );

            this.executor.execute(() -> this.runAndRelease(request));

            return turnId;
        } catch (RuntimeException e) {
            this.running.remove(id);
            throw e;
        }
    }

    private void runAndRelease(TurnRequest request) {
        try {
            this.runner.run(request);
        } finally {
            this.running.remove(request.conversationId());
        }
    }

    private List<ChatMessage> history(UUID conversationId) {
        List<ChatMessage> messages = new ArrayList<>();

        for (ConversationEvent event : this.store.findAfter(conversationId, 0)) {
            if (event.type() == EventType.USER_MESSAGE) {
                messages.add(new ChatMessage(ChatMessage.Role.USER, String.valueOf(event.payload().get("text"))));
            } else if (event.type() == EventType.ASSISTANT_MESSAGE) {
                messages.add(new ChatMessage(ChatMessage.Role.ASSISTANT, String.valueOf(event.payload().get("text"))));
            }
        }

        int keep = this.settings.historyTurns() * 2;

        return messages.size() <= keep ? messages : messages.subList(messages.size() - keep, messages.size());
    }
}
