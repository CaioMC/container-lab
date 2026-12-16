package io.github.caiomc.containerlab.core.container.port.event;

import io.github.caiomc.containerlab.core.container.domain.model.ContainerSession;

/**
 * Avisa quem acompanha a conversa que um container mudou (painel de ciclo de vida).
 */
public interface ContainerEventsPort {

    void changed(ContainerSession session);
}
