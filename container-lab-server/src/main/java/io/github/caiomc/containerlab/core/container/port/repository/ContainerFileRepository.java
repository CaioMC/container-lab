package io.github.caiomc.containerlab.core.container.port.repository;

import java.util.List;
import java.util.Optional;

import io.github.caiomc.containerlab.core.container.domain.model.ContainerFile;

public interface ContainerFileRepository {

    void save(ContainerFile file);

    Optional<ContainerFile> find(String fileId);

    List<ContainerFile> findByContainer(String containerId);
}
