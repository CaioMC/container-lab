package io.github.caiomc.containerlab.core.container.usecase;

import io.github.caiomc.containerlab.core.container.domain.model.ContainerSession;
import io.github.caiomc.containerlab.core.container.usecase.command.UsedContainerCommand;

/**
 * Registra o que aconteceu com o container durante o turno.
 */
public interface RecordContainerUseCase {

    /** Primeira notícia do container no turno: abre a sessão ou conta um reuso. */
    ContainerSession used(UsedContainerCommand command);

    /** Uma chamada de código terminou nele. */
    ContainerSession executed(String containerId);

    /** A API recusou o reuso. */
    ContainerSession lost(
            String containerId,
            String reason
    );
}
