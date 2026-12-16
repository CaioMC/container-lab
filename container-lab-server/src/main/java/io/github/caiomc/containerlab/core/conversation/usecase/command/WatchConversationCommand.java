package io.github.caiomc.containerlab.core.conversation.usecase.command;

import java.util.UUID;

/**
 * @param lastSeq maior {@code seq} que o cliente já tem (0 = tudo)
 */
public record WatchConversationCommand(
        UUID conversationId,
        long lastSeq
) {

    public WatchConversationCommand {
        if (lastSeq < 0) {
            throw new IllegalArgumentException("lastSeq não pode ser negativo");
        }
    }
}
