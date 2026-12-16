package io.github.caiomc.containerlab.adapters.conversation.websocket.handler;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.github.caiomc.containerlab.adapters.conversation.websocket.mapper.EventMessageMapper;
import io.github.caiomc.containerlab.adapters.conversation.websocket.message.ClientCommandMessage;
import io.github.caiomc.containerlab.core.conversation.domain.exception.ConversationNotFoundException;
import io.github.caiomc.containerlab.core.conversation.domain.exception.TurnInProgressException;
import io.github.caiomc.containerlab.core.conversation.usecase.ConversationWatch;
import io.github.caiomc.containerlab.core.conversation.usecase.SendMessageUseCase;
import io.github.caiomc.containerlab.core.conversation.usecase.WatchConversationUseCase;

import static java.util.Objects.isNull;

/**
 * {@code WS /ws/conversations/{id}?lastSeq=N} (o mesmo protocolo do Nexo): envia os eventos com
 * {@code seq > N} já gravados e depois os novos, ao vivo; recebe {@code user.message}. Traduz
 * (mapper) e delega (casos de uso).
 */
@Component
public class ConversationWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(ConversationWebSocketHandler.class);

    public static final CloseStatus BAD_REQUEST = new CloseStatus(4400, "lastSeq ou caminho inválido");
    public static final CloseStatus NOT_FOUND = new CloseStatus(4404, "conversa não encontrada");

    private static final String WATCH = "lab.watch";
    private static final String CONVERSATION = "lab.conversation";
    private static final String SENDER = "lab.sender";

    private static final int SEND_TIME_LIMIT_MS = 10_000;
    private static final int BUFFER_LIMIT_BYTES = 8 * 1024 * 1024;

    private final WatchConversationUseCase watch;
    private final SendMessageUseCase send;

    private final EventMessageMapper mapper;
    private final ObjectMapper json;

    public ConversationWebSocketHandler(
            WatchConversationUseCase watch,
            SendMessageUseCase send,
            EventMessageMapper mapper,
            ObjectMapper json
    ) {
        this.watch = watch;
        this.send = send;
        this.mapper = mapper;
        this.json = json;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws IOException {
        UUID conversationId;
        long lastSeq;

        try {
            conversationId = this.conversationId(session.getUri());
            lastSeq = this.lastSeq(session.getUri());
        } catch (IllegalArgumentException | NullPointerException e) {
            session.close(BAD_REQUEST);

            return;
        }

        WebSocketSession sender = new ConcurrentWebSocketSessionDecorator(session, SEND_TIME_LIMIT_MS, BUFFER_LIMIT_BYTES);

        session.getAttributes().put(SENDER, sender);
        session.getAttributes().put(CONVERSATION, conversationId);

        try {
            ConversationWatch subscription = this.watch.watch(
                    this.mapper.toWatchCommand(conversationId, lastSeq),
                    event -> this.write(sender, this.mapper.toMessage(event))
            );

            session.getAttributes().put(WATCH, subscription);
        } catch (ConversationNotFoundException e) {
            session.close(NOT_FOUND);
        }
    }

    @Override
    protected void handleTextMessage(
            WebSocketSession session,
            TextMessage message
    ) {
        WebSocketSession sender = (WebSocketSession) session.getAttributes().get(SENDER);
        UUID conversationId = (UUID) session.getAttributes().get(CONVERSATION);
        ClientCommandMessage command;

        try {
            command = this.json.readValue(message.getPayload(), ClientCommandMessage.class);
        } catch (JsonProcessingException e) {
            this.write(sender, this.mapper.toNack(null, "INVALID_PAYLOAD", "JSON inválido"));

            return;
        }

        if (!ClientCommandMessage.USER_MESSAGE.equals(command.type())) {
            this.write(sender, this.mapper.toNack(command.id(), "UNKNOWN_COMMAND", "Comando desconhecido: " + command.type()));

            return;
        }

        try {
            UUID turnId = this.send.send(this.mapper.toSendCommand(conversationId, command));

            this.write(sender, this.mapper.toAck(command.id(), turnId));
        } catch (TurnInProgressException e) {
            this.write(sender, this.mapper.toNack(command.id(), "TURN_IN_PROGRESS", e.getMessage()));
        } catch (ConversationNotFoundException e) {
            this.write(sender, this.mapper.toNack(command.id(), "NOT_FOUND", e.getMessage()));
        } catch (IllegalArgumentException e) {
            this.write(sender, this.mapper.toNack(command.id(), "INVALID_PAYLOAD", e.getMessage()));
        }
    }

    @Override
    public void afterConnectionClosed(
            WebSocketSession session,
            CloseStatus status
    ) {
        if (session.getAttributes().get(WATCH) instanceof ConversationWatch subscription) {
            subscription.close();
        }
    }

    private void write(
            WebSocketSession sender,
            Object message
    ) {
        if (!sender.isOpen()) {
            return;
        }

        try {
            sender.sendMessage(new TextMessage(this.json.writeValueAsString(message)));
        } catch (JsonProcessingException e) {
            log.warn("Mensagem do WebSocket não serializável: {}", e.getMessage());
        } catch (IOException e) {
            throw new IllegalStateException("Falha enviando pelo WebSocket", e);
        }
    }

    private UUID conversationId(URI uri) {
        String path = uri.getPath();

        return UUID.fromString(path.substring(path.lastIndexOf('/') + 1));
    }

    private long lastSeq(URI uri) {
        Map<String, List<String>> query = UriComponentsBuilder.fromUri(uri).build().getQueryParams();
        String value = isNull(query.get("lastSeq")) ? null : query.get("lastSeq").getFirst();

        if (isNull(value)) {
            return 0;
        }

        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("lastSeq inválido: " + value);
        }
    }
}
