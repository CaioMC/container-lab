package io.github.caiomc.containerlab.core.conversation.usecase;

import io.github.caiomc.containerlab.core.conversation.usecase.command.WatchConversationCommand;

public interface WatchConversationUseCase {

    /** Entrega os eventos com {@code seq > lastSeq} já gravados e depois os novos, ao vivo. */
    ConversationWatch watch(
            WatchConversationCommand command,
            ConversationEventListener listener
    );
}
