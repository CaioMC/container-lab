package io.github.caiomc.containerlab.core.container.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import io.github.caiomc.containerlab.core.container.domain.model.ContainerFile;
import io.github.caiomc.containerlab.core.container.domain.model.ContainerSession;
import io.github.caiomc.containerlab.core.container.domain.model.ContainerStatus;
import io.github.caiomc.containerlab.core.container.port.event.ContainerEventsPort;
import io.github.caiomc.containerlab.core.container.port.repository.ContainerFileRepository;
import io.github.caiomc.containerlab.core.container.port.repository.ContainerSessionRepository;
import io.github.caiomc.containerlab.core.container.usecase.ChooseContainerUseCase;
import io.github.caiomc.containerlab.core.container.usecase.ExpireContainersUseCase;
import io.github.caiomc.containerlab.core.container.usecase.RecordContainerUseCase;
import io.github.caiomc.containerlab.core.container.usecase.command.ChooseContainerCommand;
import io.github.caiomc.containerlab.core.container.usecase.command.UsedContainerCommand;
import io.github.caiomc.containerlab.core.container.usecase.result.ContainerChoice;

import static java.util.Objects.isNull;

/**
 * Ciclo de vida dos containers de cada conversa: escolhe reaproveitar ou abrir, conta execuções e
 * reusos, e expira os que passaram de 20 min sem uso. Toda mudança é anunciada pelo
 * {@link ContainerEventsPort} para o painel lateral.
 */
@Service
public class ContainerLifecycleService implements ChooseContainerUseCase, RecordContainerUseCase, ExpireContainersUseCase {

    private static final Logger log = LoggerFactory.getLogger(ContainerLifecycleService.class);

    private final ContainerSessionRepository sessions;
    private final ContainerFileRepository files;
    private final ContainerEventsPort events;

    private final ContainerSettings settings;
    private final Clock clock;

    public ContainerLifecycleService(
            ContainerSessionRepository sessions,
            ContainerFileRepository files,
            ContainerEventsPort events,
            ContainerSettings settings,
            Clock clock
    ) {
        this.sessions = sessions;
        this.files = files;
        this.events = events;
        this.settings = settings;
        this.clock = clock;
    }

    @Override
    public synchronized ContainerChoice choose(ChooseContainerCommand command) {
        Instant now = this.clock.instant();
        List<ContainerSession> all = this.sessions.findByConversation(command.conversationId());

        for (ContainerSession session : all) {
            if (session.status().isActive() && !session.usableAt(now)) {
                this.store(session.expired());
            }
        }

        Optional<ContainerSession> alive = this.sessions.findByConversation(command.conversationId())
                .stream()
                .filter(session -> session.usableAt(now))
                .max(Comparator.comparing(ContainerSession::lastActivityAt));

        if (alive.isPresent()) {
            ContainerSession session = alive.get();
            boolean pin = isNull(command.pinDeployment()) ? this.settings.pinDeployment() : command.pinDeployment();

            return new ContainerChoice.Reuse(
                    session.containerId(),
                    pin ? session.deployment() : null,
                    this.files.findByContainer(session.containerId()).stream().map(ContainerFile::filename).toList()
            );
        }

        return new ContainerChoice.Fresh(this.whyFresh(all));
    }

    @Override
    public synchronized ContainerSession used(UsedContainerCommand command) {
        Instant now = this.clock.instant();
        Optional<ContainerSession> known = this.sessions.find(command.containerId());

        if (known.isPresent() && known.get().usableAt(now)) {
            log.info("Container {} reaproveitado na conversa {}", command.containerId(), command.conversationId());

            return this.store(known.get().reused(now, this.settings.idleTimeout()));
        }

        log.info("Container {} aberto na conversa {} ({})", command.containerId(), command.conversationId(), command.deployment());

        return this.store(
                ContainerSession.opened(
                        command.containerId(),
                        command.conversationId(),
                        command.deployment(),
                        now,
                        this.settings.idleTimeout()
                )
        );
    }

    @Override
    public synchronized ContainerSession executed(String containerId) {
        ContainerSession session = this.require(containerId);

        if (!session.status().isActive()) {
            return session;
        }

        return this.store(session.executed(this.clock.instant(), this.settings.idleTimeout()));
    }

    @Override
    public synchronized ContainerSession lost(
            String containerId,
            String reason
    ) {
        log.warn("Container {} recusado pela API: {}", containerId, reason);

        return this.store(this.require(containerId).lost(reason));
    }

    @Override
    public synchronized List<ContainerSession> expire() {
        Instant now = this.clock.instant();

        return this.sessions.findActive()
                .stream()
                .filter(session -> !session.usableAt(now))
                .map(session -> this.store(session.expired()))
                .toList();
    }

    private String whyFresh(List<ContainerSession> all) {
        if (all.isEmpty()) {
            return "primeira execução da conversa";
        }

        ContainerSession last = all.getLast();

        if (last.status() == ContainerStatus.LOST) {
            return "o container " + last.containerId() + " foi recusado pela API: " + last.lostReason();
        }

        return "o container " + last.containerId() + " expirou (" + this.settings.idleTimeout().toMinutes() + " min sem uso)";
    }

    private ContainerSession require(String containerId) {
        ContainerSession session = this.sessions.find(containerId).orElse(null);

        if (isNull(session)) {
            throw new IllegalStateException("Container desconhecido: " + containerId);
        }

        return session;
    }

    private ContainerSession store(ContainerSession session) {
        this.sessions.save(session);
        this.events.changed(session);

        return session;
    }
}
