package io.github.caiomc.containerlab.adapters.conversation.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code lab.conversation.*}.
 *
 * @param webOrigin única origem aceita no WebSocket (o front em desenvolvimento)
 */
@ConfigurationProperties(prefix = "lab.conversation")
public record ConversationProperties(
        int historyTurns,
        String webOrigin
) {
}
