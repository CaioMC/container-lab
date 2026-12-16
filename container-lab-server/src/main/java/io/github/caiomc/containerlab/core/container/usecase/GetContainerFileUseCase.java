package io.github.caiomc.containerlab.core.container.usecase;

import io.github.caiomc.containerlab.core.container.domain.model.ContainerFile;

public interface GetContainerFileUseCase {

    /** Arquivo já trazido do container, para download. */
    ContainerFile get(String fileId);
}
