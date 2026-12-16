package io.github.caiomc.containerlab.core.conversation.application;

import java.time.Clock;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import io.github.caiomc.containerlab.core.conversation.domain.model.ConversationEvent;
import io.github.caiomc.containerlab.core.conversation.domain.model.EventType;
import io.github.caiomc.containerlab.core.conversation.port.event.EventStorePort;
import io.github.caiomc.containerlab.core.conversation.usecase.ConversationEventListener;
import io.github.caiomc.containerlab.core.conversation.usecase.ConversationWatch;
import io.github.caiomc.containerlab.core.conversation.usecase.PublishEventUseCase;
import io.github.caiomc.containerlab.core.conversation.usecase.WatchConversationUseCase;
import io.github.caiomc.containerlab.core.conversation.usecase.command.WatchConversationCommand;

import static java.util.Objects.isNull;

/**
 * O narrador (mesmo desenho do Nexo): grava cada evento, onde ele ganha {@code seq}, e entrega a
 * quem acompanha a conversa.
 *
 * <p>Gravar + distribuir e reproduzir + assinar acontecem sob o mesmo lock por conversa: quem
 * reconecta recebe o histórico e depois o ao vivo, sem buraco nem repetição.
 */
@Service
public class ConversationEventHubService implements PublishEventUseCase, WatchConversationUseCase {

    private static final Logger log = LoggerFactory.getLogger(ConversationEventHubService.class);

    private final EventStorePort store;
    private final ConversationService conversations;

    private final Clock clock;

    private final Map<UUID, Object> locks = new ConcurrentHashMap<>();
    private final Map<UUID, Set<ConversationEventListener>> listeners = new ConcurrentHashMap<>();

    public ConversationEventHubService(
            EventStorePort store,
            ConversationService conversations,
            Clock clock
    ) {
        this.store = store;
        this.conversations = conversations;
        this.clock = clock;
    }

    @Override
    public ConversationEvent publish(
            UUID conversationId,
            UUID turnId,
            EventType type,
            Map<String, Object> payload
    ) {
        synchronized (this.lockFor(conversationId)) {
            ConversationEvent stored = this.store.append(
                    conversationId,
                    turnId,
                    type,
                    payload,
                    this.clock.instant()
            );

            for (ConversationEventListener listener : this.listeners.getOrDefault(conversationId, Set.of())) {
                this.deliver(listener, stored);
            }

            return stored;
        }
    }

    @Override
    public ConversationWatch watch(
            WatchConversationCommand command,
            ConversationEventListener listener
    ) {
        UUID id = this.conversations.require(command.conversationId()).id();

        synchronized (this.lockFor(id)) {
            for (ConversationEvent event : this.store.findAfter(id, command.lastSeq())) {
                this.deliver(listener, event);
            }

            this.listeners.computeIfAbsent(id, key -> new CopyOnWriteArraySet<>()).add(listener);
        }

        return () -> this.unsubscribe(id, listener);
    }

    private void unsubscribe(
            UUID id,
            ConversationEventListener listener
    ) {
        Set<ConversationEventListener> current = this.listeners.get(id);

        if (isNull(current)) {
            return;
        }

        current.remove(listener);
    }

    private Object lockFor(UUID id) {
        return this.locks.computeIfAbsent(id, key -> new Object());
    }

    /**
     * Um ouvinte com problema (WebSocket fechado) não pode parar o turno nem os outros ouvintes.
     */
    private void deliver(
            ConversationEventListener listener,
            ConversationEvent event
    ) {
        try {
            listener.onEvent(event);
        } catch (RuntimeException e) {
            log.debug("Ouvinte da conversa {} falhou no evento {}: {}", event.conversationId(), event.seq(), e.getMessage());
        }
    }
}
