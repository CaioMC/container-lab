package io.github.caiomc.containerlab.adapters.container.events;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

import io.github.caiomc.containerlab.core.container.domain.model.ContainerSession;
import io.github.caiomc.containerlab.core.container.port.event.ContainerEventsPort;
import io.github.caiomc.containerlab.core.conversation.domain.model.EventType;
import io.github.caiomc.containerlab.core.conversation.usecase.PublishEventUseCase;

import static java.util.Objects.nonNull;

/**
 * Cada mudança de container vira um {@code container.updated} na conversa dona dele.
 */
@Component
public class ConversationContainerEventsAdapter implements ContainerEventsPort {

    private final PublishEventUseCase publish;

    public ConversationContainerEventsAdapter(PublishEventUseCase publish) {
        this.publish = publish;
    }

    @Override
    public void changed(ContainerSession session) {
        this.publish.publish(
                session.conversationId(),
                null,
                EventType.CONTAINER_UPDATED,
                toPayload(session)
        );
    }

    public static Map<String, Object> toPayload(ContainerSession session) {
        Map<String, Object> payload = new LinkedHashMap<>();

        payload.put("containerId", session.containerId());
        payload.put("status", session.status().name());
        payload.put("createdAt", session.createdAt().toString());
        payload.put("lastActivityAt", session.lastActivityAt().toString());
        payload.put("expiresAt", session.expiresAt().toString());
        payload.put("executions", session.executions());
        payload.put("reuses", session.reuses());

        if (nonNull(session.deployment())) {
            payload.put("deployment", session.deployment());
        }

        if (nonNull(session.lostReason())) {
            payload.put("lostReason", session.lostReason());
        }

        return payload;
    }
}
