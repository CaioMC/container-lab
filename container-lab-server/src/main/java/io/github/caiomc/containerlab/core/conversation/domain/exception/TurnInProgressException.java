package io.github.caiomc.containerlab.core.conversation.domain.exception;

import java.util.UUID;

public class TurnInProgressException extends RuntimeException {

    public TurnInProgressException(UUID conversationId) {
        super("A conversa " + conversationId + " já tem um turno em andamento; espere ele terminar");
    }
}
