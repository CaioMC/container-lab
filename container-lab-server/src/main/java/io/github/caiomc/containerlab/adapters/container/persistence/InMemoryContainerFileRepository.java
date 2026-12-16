package io.github.caiomc.containerlab.adapters.container.persistence;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Repository;

import io.github.caiomc.containerlab.core.container.domain.model.ContainerFile;
import io.github.caiomc.containerlab.core.container.port.repository.ContainerFileRepository;

/**
 * Arquivos trazidos dos containers, na memória do servidor (somem ao reiniciar).
 */
@Repository
public class InMemoryContainerFileRepository implements ContainerFileRepository {

    private final Map<String, ContainerFile> files = new ConcurrentHashMap<>();

    @Override
    public void save(ContainerFile file) {
        this.files.put(file.fileId(), file);
    }

    @Override
    public Optional<ContainerFile> find(String fileId) {
        return Optional.ofNullable(this.files.get(fileId));
    }

    @Override
    public List<ContainerFile> findByContainer(String containerId) {
        return this.files.values()
                .stream()
                .filter(file -> file.containerId().equals(containerId))
                .sorted(Comparator.comparing(ContainerFile::createdAt))
                .toList();
    }
}
