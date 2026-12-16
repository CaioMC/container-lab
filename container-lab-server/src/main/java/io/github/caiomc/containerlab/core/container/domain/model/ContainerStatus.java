package io.github.caiomc.containerlab.core.container.domain.model;

/**
 * Estados de um container do code interpreter visto pela conversa.
 */
public enum ContainerStatus {
    /** Usado há menos de 20 min: dá para reaproveitar no próximo turno. */
    ACTIVE,
    /** Passou do tempo de inatividade; a OpenAI já descartou os arquivos. */
    EXPIRED,
    /** A API recusou o reuso (container de outra org ou já descartado). */
    LOST;

    public boolean isActive() {
        return this == ACTIVE;
    }
}
