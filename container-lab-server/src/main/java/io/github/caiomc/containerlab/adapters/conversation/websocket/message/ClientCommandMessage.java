package io.github.caiomc.containerlab.adapters.conversation.websocket.message;

import java.util.Map;

/**
 * {@code {"kind": "command", "id": "...", "type": "user.message", "payload": {"text": "...", "pinDeployment": true}}}.
 */
public record ClientCommandMessage(
        String kind,
        String id,
        String type,
        Map<String, Object> payload
) {

    public static final String COMMAND = "command";
    public static final String USER_MESSAGE = "user.message";
}
