package io.github.caiomc.containerlab.core.container.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import io.github.caiomc.containerlab.core.container.domain.exception.ContainerFileNotFoundException;
import io.github.caiomc.containerlab.core.container.domain.model.ContainerFile;
import io.github.caiomc.containerlab.core.container.domain.model.FileDelivery;
import io.github.caiomc.containerlab.core.container.port.file.ContainerFilePort;
import io.github.caiomc.containerlab.core.container.port.file.FetchedFile;
import io.github.caiomc.containerlab.core.container.port.repository.ContainerFileRepository;
import io.github.caiomc.containerlab.core.container.usecase.CollectFileUseCase;
import io.github.caiomc.containerlab.core.container.usecase.GetContainerFileUseCase;
import io.github.caiomc.containerlab.core.container.usecase.RecordContainerUseCase;
import io.github.caiomc.containerlab.core.container.usecase.command.CollectFileCommand;

/**
 * Traz os arquivos gerados no container para o servidor. Quando o arquivo vem por base64, isso é
 * mais uma execução no container (e renova o relógio de inatividade dele).
 */
@Service
public class ContainerFileService implements CollectFileUseCase, GetContainerFileUseCase {

    private static final Logger log = LoggerFactory.getLogger(ContainerFileService.class);

    private final ContainerFilePort source;
    private final ContainerFileRepository files;
    private final RecordContainerUseCase record;

    private final Clock clock;

    public ContainerFileService(
            ContainerFilePort source,
            ContainerFileRepository files,
            RecordContainerUseCase record,
            Clock clock
    ) {
        this.source = source;
        this.files = files;
        this.record = record;
        this.clock = clock;
    }

    @Override
    public ContainerFile collect(CollectFileCommand command) {
        Instant start = this.clock.instant();
        FetchedFile fetched = this.source.fetch(
                command.containerId(),
                command.deployment(),
                command.fileId(),
                command.filename()
        );
        Instant now = this.clock.instant();
        ContainerFile file = new ContainerFile(
                command.fileId(),
                command.containerId(),
                command.conversationId(),
                command.filename(),
                fetched.content(),
                fetched.delivery(),
                Duration.between(start, now).toMillis() / 1000.0,
                now
        );

        this.files.save(file);

        if (fetched.delivery() == FileDelivery.BASE64) {
            this.record.executed(command.containerId());
        }

        log.info("Arquivo {} ({} bytes) trazido do container {} por {}", file.filename(), file.size(), file.containerId(), file.delivery());

        return file;
    }

    @Override
    public ContainerFile get(String fileId) {
        return this.files.find(fileId).orElseThrow(() -> new ContainerFileNotFoundException(fileId));
    }
}
