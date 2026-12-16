package io.github.caiomc.containerlab.core.container.application;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import io.github.caiomc.containerlab.core.container.domain.exception.FileUnavailableException;
import io.github.caiomc.containerlab.core.container.domain.model.ContainerSession;
import io.github.caiomc.containerlab.core.container.domain.model.FileDelivery;
import io.github.caiomc.containerlab.core.container.port.event.ContainerEventsPort;
import io.github.caiomc.containerlab.core.container.port.file.ContainerFilePort;
import io.github.caiomc.containerlab.core.container.port.file.FetchedFile;

import static java.util.Objects.nonNull;

final class ContainerTestDoubles {

    static final Instant NOW = Instant.parse("2026-12-16T12:00:00Z");
    static final UUID CONVERSATION = UUID.fromString("00000000-0000-0000-0000-000000000001");
    static final String ORG_1 = "gpt-5.4-mini-openai-org-1";
    static final ContainerSettings SETTINGS = new ContainerSettings(Duration.ofMinutes(20), true, 0.03);

    private ContainerTestDoubles() {
    }

    static final class RecordingEvents implements ContainerEventsPort {

        final List<ContainerSession> changes = new CopyOnWriteArrayList<>();

        @Override
        public void changed(ContainerSession session) {
            this.changes.add(session);
        }
    }

    static final class FakeFiles implements ContainerFilePort {

        FileDelivery delivery = FileDelivery.BASE64;
        RuntimeException failure;
        final List<String> fetched = new CopyOnWriteArrayList<>();

        @Override
        public FetchedFile fetch(
                String containerId,
                String deployment,
                String fileId,
                String filename
        ) {
            this.fetched.add(containerId + "/" + fileId + "@" + deployment);

            if (nonNull(this.failure)) {
                throw this.failure;
            }

            return new FetchedFile("%PDF-1.4".getBytes(StandardCharsets.US_ASCII), this.delivery);
        }

        static FakeFiles failing() {
            FakeFiles files = new FakeFiles();

            files.failure = new FileUnavailableException("download bloqueado");

            return files;
        }
    }
}
