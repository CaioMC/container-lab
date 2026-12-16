package io.github.caiomc.containerlab.adapters.conversation.websocket.mapper;

import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import io.github.caiomc.containerlab.adapters.conversation.websocket.message.AckMessage;
import io.github.caiomc.containerlab.adapters.conversation.websocket.message.ClientCommandMessage;
import io.github.caiomc.containerlab.adapters.conversation.websocket.message.EventMessage;
import io.github.caiomc.containerlab.adapters.conversation.websocket.message.NackMessage;
import io.github.caiomc.containerlab.core.conversation.domain.model.ConversationEvent;
import io.github.caiomc.containerlab.core.conversation.usecase.command.SendMessageCommand;
import io.github.caiomc.containerlab.core.conversation.usecase.command.WatchConversationCommand;

import static java.util.Objects.isNull;

/** Tradução entre as mensagens do WebSocket e o domínio da conversa. */
@Component
public class EventMessageMapper {

    public EventMessage toMessage(ConversationEvent event) {
        return new EventMessage(
                EventMessage.EVENT,
                event.seq(),
                event.conversationId(),
                event.turnId(),
                event.type().wire(),
                event.at(),
                event.payload()
        );
    }

    public WatchConversationCommand toWatchCommand(
            UUID conversationId,
            long lastSeq
    ) {
        return new WatchConversationCommand(conversationId, lastSeq);
    }

    public SendMessageCommand toSendCommand(
            UUID conversationId,
            ClientCommandMessage command
    ) {
        Map<String, Object> payload = isNull(command.payload()) ? Map.of() : command.payload();
        Object text = payload.get("text");
        Object pin = payload.get("pinDeployment");

        return new SendMessageCommand(
                conversationId,
                isNull(text) ? null : String.valueOf(text),
                pin instanceof Boolean value ? value : null
        );
    }

    public AckMessage toAck(
            String commandId,
            UUID turnId
    ) {
        return new AckMessage(
                AckMessage.ACK,
                commandId,
                turnId
        );
    }

    public NackMessage toNack(
            String commandId,
            String code,
            String message
    ) {
        return new NackMessage(
                NackMessage.NACK,
                commandId,
                code,
                message
        );
    }
}
