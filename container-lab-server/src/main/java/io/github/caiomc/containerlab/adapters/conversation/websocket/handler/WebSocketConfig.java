package io.github.caiomc.containerlab.adapters.conversation.websocket.handler;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

import io.github.caiomc.containerlab.adapters.conversation.config.ConversationProperties;

/**
 * {@code /ws/conversations/{id}}. Só a origem do front ({@code LAB_WEB_ORIGIN}) abre o socket.
 */
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final ConversationWebSocketHandler handler;
    private final ConversationProperties conversation;

    public WebSocketConfig(
            ConversationWebSocketHandler handler,
            ConversationProperties conversation
    ) {
        this.handler = handler;
        this.conversation = conversation;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(this.handler, "/ws/conversations/*")
                .setAllowedOrigins(this.conversation.webOrigin());
    }
}
