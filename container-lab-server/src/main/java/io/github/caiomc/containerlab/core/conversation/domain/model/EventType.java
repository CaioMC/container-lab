package io.github.caiomc.containerlab.core.conversation.domain.model;

/**
 * Tudo que o servidor conta sobre a conversa. O nome no fio é o {@link #wire()}.
 */
public enum EventType {
    /** Mensagem do usuário. */
    USER_MESSAGE("message.user"),
    TURN_STARTED("turn.started"),
    /** Cartão "container abrindo": novo ou reaproveitado, e por quê. */
    CONTAINER_OPENING("container.opening"),
    /** O reuso foi recusado pela API; o turno segue com container novo. */
    CONTAINER_FALLBACK("container.fallback"),
    /** A API devolveu o container do turno (id, deployment, novo ou reaproveitado). */
    CONTAINER_READY("container.ready"),
    /** Estado do container mudou (painel lateral). */
    CONTAINER_UPDATED("container.updated"),
    CODE_STARTED("code.started"),
    CODE_DELTA("code.delta"),
    CODE_DONE("code.done"),
    CODE_RUNNING("code.running"),
    /** A execução terminou: logs, status e tempo. */
    CODE_COMPLETED("code.completed"),
    FILE_READY("file.ready"),
    FILE_FAILED("file.failed"),
    ASSISTANT_DELTA("assistant.delta"),
    ASSISTANT_MESSAGE("assistant.message"),
    TURN_COMPLETED("turn.completed"),
    TURN_FAILED("turn.failed");

    private final String wire;

    EventType(String wire) {
        this.wire = wire;
    }

    public String wire() {
        return this.wire;
    }
}
