package io.github.caiomc.containerlab.core.container.usecase;

import java.util.List;

import io.github.caiomc.containerlab.core.container.domain.model.ContainerSession;

public interface ExpireContainersUseCase {

    /** Marca como expirados os containers sem uso há mais que o tempo de inatividade. */
    List<ContainerSession> expire();
}
