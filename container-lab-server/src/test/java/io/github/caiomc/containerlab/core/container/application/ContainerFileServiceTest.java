package io.github.caiomc.containerlab.core.container.application;

import org.junit.jupiter.api.Test;

import io.github.caiomc.containerlab.adapters.container.persistence.InMemoryContainerFileRepository;
import io.github.caiomc.containerlab.adapters.container.persistence.InMemoryContainerSessionRepository;
import io.github.caiomc.containerlab.core.container.domain.exception.ContainerFileNotFoundException;
import io.github.caiomc.containerlab.core.container.domain.exception.FileUnavailableException;
import io.github.caiomc.containerlab.core.container.domain.model.ContainerFile;
import io.github.caiomc.containerlab.core.container.domain.model.FileDelivery;
import io.github.caiomc.containerlab.core.container.usecase.command.CollectFileCommand;
import io.github.caiomc.containerlab.core.container.usecase.command.UsedContainerCommand;
import io.github.caiomc.containerlab.support.MutableClock;

import static io.github.caiomc.containerlab.core.container.application.ContainerTestDoubles.CONVERSATION;
import static io.github.caiomc.containerlab.core.container.application.ContainerTestDoubles.NOW;
import static io.github.caiomc.containerlab.core.container.application.ContainerTestDoubles.ORG_1;
import static io.github.caiomc.containerlab.core.container.application.ContainerTestDoubles.SETTINGS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ContainerFileServiceTest {

    private final MutableClock clock = new MutableClock(NOW);
    private final InMemoryContainerSessionRepository sessions = new InMemoryContainerSessionRepository();
    private final InMemoryContainerFileRepository files = new InMemoryContainerFileRepository();
    private final ContainerLifecycleService lifecycle = new ContainerLifecycleService(
            this.sessions,
            this.files,
            new ContainerTestDoubles.RecordingEvents(),
            SETTINGS,
            this.clock
    );
    private final ContainerTestDoubles.FakeFiles source = new ContainerTestDoubles.FakeFiles();
    private final ContainerFileService service = new ContainerFileService(
            this.source,
            this.files,
            this.lifecycle,
            this.clock
    );

    @Test
    void arquivoPorBase64ContaComoExecucaoNoContainer() {
        this.lifecycle.used(new UsedContainerCommand(CONVERSATION, "cntr_a", ORG_1));

        ContainerFile file = this.service.collect(this.command());

        assertThat(file.delivery()).isEqualTo(FileDelivery.BASE64);
        assertThat(file.contentType()).isEqualTo("application/pdf");
        assertThat(this.source.fetched).containsExactly("cntr_a/cfile_1@" + ORG_1);
        assertThat(this.sessions.find("cntr_a").orElseThrow().executions()).isEqualTo(1);
        assertThat(this.service.get("cfile_1").filename()).isEqualTo("vendas.pdf");
    }

    @Test
    void downloadOficialNaoContaExecucao() {
        this.source.delivery = FileDelivery.DOWNLOAD;
        this.lifecycle.used(new UsedContainerCommand(CONVERSATION, "cntr_a", ORG_1));

        this.service.collect(this.command());

        assertThat(this.sessions.find("cntr_a").orElseThrow().executions()).isZero();
    }

    @Test
    void falhaAoTrazerNaoGuardaNada() {
        ContainerFileService failing = new ContainerFileService(
                ContainerTestDoubles.FakeFiles.failing(),
                this.files,
                this.lifecycle,
                this.clock
        );

        assertThatThrownBy(() -> failing.collect(this.command())).isInstanceOf(FileUnavailableException.class);
        assertThatThrownBy(() -> this.service.get("cfile_1")).isInstanceOf(ContainerFileNotFoundException.class);
    }

    private CollectFileCommand command() {
        return new CollectFileCommand(
                CONVERSATION,
                "cntr_a",
                ORG_1,
                "cfile_1",
                "vendas.pdf"
        );
    }
}
