package io.github.caiomc.containerlab.adapters.conversation.websocket.message;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * {@code {"kind": "event", "seq": 42, "type": "container.ready", ...}}: um evento da conversa no WebSocket.
 */
public record EventMessage(
        String kind,
        long seq,
        UUID conversationId,
        UUID turnId,
        String type,
        Instant at,
        Map<String, Object> payload
) {

    public static final String EVENT = "event";
}
