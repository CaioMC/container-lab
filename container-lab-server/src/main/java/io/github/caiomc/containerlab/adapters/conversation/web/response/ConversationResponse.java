package io.github.caiomc.containerlab.adapters.conversation.web.response;

import java.time.Instant;
import java.util.UUID;

public record ConversationResponse(
        UUID id,
        String title,
        Instant createdAt
) {
}
