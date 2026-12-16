package io.github.caiomc.containerlab.core.container.usecase;

import io.github.caiomc.containerlab.core.container.usecase.command.ChooseContainerCommand;
import io.github.caiomc.containerlab.core.container.usecase.result.ContainerChoice;

public interface ChooseContainerUseCase {

    /** Decide entre reaproveitar o container vivo da conversa ou abrir um novo. */
    ContainerChoice choose(ChooseContainerCommand command);
}
