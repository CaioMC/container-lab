package io.github.caiomc.containerlab.core.container.usecase;

import io.github.caiomc.containerlab.core.container.domain.model.ContainerFile;
import io.github.caiomc.containerlab.core.container.usecase.command.CollectFileCommand;

public interface CollectFileUseCase {

    /** Traz o arquivo citado pelo modelo para o servidor e o guarda. */
    ContainerFile collect(CollectFileCommand command);
}
