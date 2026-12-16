package io.github.caiomc.containerlab.core.conversation.application;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.caiomc.containerlab.adapters.container.persistence.InMemoryContainerFileRepository;
import io.github.caiomc.containerlab.adapters.container.persistence.InMemoryContainerSessionRepository;
import io.github.caiomc.containerlab.core.container.application.ContainerFileService;
import io.github.caiomc.containerlab.core.container.application.ContainerLifecycleService;
import io.github.caiomc.containerlab.core.container.application.ContainerSettings;
import io.github.caiomc.containerlab.core.container.domain.model.ContainerStatus;
import io.github.caiomc.containerlab.core.container.domain.model.FileDelivery;
import io.github.caiomc.containerlab.core.container.port.file.FetchedFile;
import io.github.caiomc.containerlab.core.conversation.domain.exception.ContainerUnavailableException;
import io.github.caiomc.containerlab.core.conversation.domain.model.ConversationEvent;
import io.github.caiomc.containerlab.core.conversation.domain.model.EventType;
import io.github.caiomc.containerlab.support.MutableClock;

import static io.github.caiomc.containerlab.core.conversation.application.ContainerFixtures.NOW;
import static io.github.caiomc.containerlab.core.conversation.application.ContainerFixtures.ORG_1;
import static io.github.caiomc.containerlab.core.conversation.application.ContainerFixtures.ORG_2;
import static io.github.caiomc.containerlab.core.conversation.application.ContainerFixtures.codeRun;
import static io.github.caiomc.containerlab.core.conversation.application.ContainerFixtures.pdf;
import static org.assertj.core.api.Assertions.assertThat;

class TurnRunnerTest {

    private static final UUID CONVERSATION = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private final MutableClock clock = new MutableClock(NOW);
    private final InMemoryContainerSessionRepository sessions = new InMemoryContainerSessionRepository();
    private final InMemoryContainerFileRepository files = new InMemoryContainerFileRepository();
    private final ConversationTestDoubles.RecordingPublisher events = new ConversationTestDoubles.RecordingPublisher();
    private final ContainerLifecycleService lifecycle = new ContainerLifecycleService(
            this.sessions,
            this.files,
            session -> this.events.publish(session.conversationId(), null, EventType.CONTAINER_UPDATED, Map.of("containerId", session.containerId())),
            new ContainerSettings(Duration.ofMinutes(20), true, 0.03),
            this.clock
    );
    private final ContainerFileService collect = new ContainerFileService(
            (containerId, deployment, fileId, filename) -> new FetchedFile(new byte[] {'%', 'P'}, FileDelivery.BASE64),
            this.files,
            this.lifecycle,
            this.clock
    );
    private final ConversationTestDoubles.ScriptedModel model = new ConversationTestDoubles.ScriptedModel();
    private final TurnRunner runner = new TurnRunner(
            this.model,
            this.events,
            this.lifecycle,
            this.lifecycle,
            this.collect,
            this.clock
    );

    @Test
    void primeiroTurnoAbreContainerNovoTrazOArquivoETrocaOLinkSandbox() {
        this.model.then(listener -> codeRun(listener, "cntr_a", ORG_1), pdf("cntr_a", ORG_1));

        this.runner.run(this.request("gere um PDF"));

        assertThat(this.events.types()).containsExactly(
                EventType.CONTAINER_OPENING,
                EventType.CONTAINER_READY,
                EventType.CODE_STARTED,
                EventType.CODE_DELTA,
                EventType.CODE_DONE,
                EventType.CODE_RUNNING,
                EventType.CODE_COMPLETED,
                EventType.ASSISTANT_DELTA,
                EventType.FILE_READY,
                EventType.ASSISTANT_MESSAGE,
                EventType.TURN_COMPLETED
        );
        assertThat(this.events.first(EventType.CONTAINER_OPENING).payload()).containsEntry("mode", "NEW");
        assertThat(this.events.first(EventType.CONTAINER_READY).payload()).containsEntry("reused", false).containsEntry("deployment", ORG_1);
        assertThat(this.events.first(EventType.FILE_READY).payload()).containsEntry("delivery", "BASE64").containsEntry("url", "/api/files/cfile_1");
        assertThat(this.events.first(EventType.ASSISTANT_MESSAGE).payload().get("text")).isEqualTo("Pronto: [vendas.pdf](/api/files/cfile_1)");
        assertThat(this.model.turns.getFirst().containerId()).isNull();
    }

    @Test
    void segundoTurnoReaproveitaOContainerNoMesmoDeploymentEContaOReuso() {
        this.model.then(listener -> codeRun(listener, "cntr_a", ORG_1), pdf("cntr_a", ORG_1));
        this.model.then(listener -> codeRun(listener, "cntr_a", ORG_1), pdf("cntr_a", ORG_1));
        this.runner.run(this.request("gere um PDF"));
        this.clock.advance(Duration.ofMinutes(2));
        this.events.events.clear();

        this.runner.run(this.request("agora um Word"));

        assertThat(this.model.turns.getLast().containerId()).isEqualTo("cntr_a");
        assertThat(this.model.turns.getLast().deployment()).isEqualTo(ORG_1);
        assertThat(this.model.turns.getLast().instructions()).contains("já tem em /mnt/data: vendas.pdf");
        assertThat(this.events.first(EventType.CONTAINER_OPENING).payload()).containsEntry("mode", "REUSE").containsEntry("pinned", true);
        assertThat(this.events.first(EventType.CONTAINER_READY).payload()).containsEntry("reused", true).containsEntry("reuses", 1);
        assertThat(this.events.first(EventType.TURN_COMPLETED).payload()).containsEntry("reused", true);
    }

    @Test
    void reusoRecusadoPelaOutraOrgCaiNumContainerNovoEDizOMotivo() {
        this.model.then(listener -> codeRun(listener, "cntr_a", ORG_1), pdf("cntr_a", ORG_1));
        this.model.thenFail(new ContainerUnavailableException("HTTP 404: Container with id 'cntr_a' not found."));
        this.model.then(listener -> codeRun(listener, "cntr_b", ORG_2), pdf("cntr_b", ORG_2));
        this.runner.run(this.request("gere um PDF"));
        this.events.events.clear();

        this.runner.run(new TurnRequest(CONVERSATION, UUID.randomUUID(), "agora um Word", false, List.of()));

        assertThat(this.events.types()).startsWith(
                EventType.CONTAINER_OPENING,
                EventType.CONTAINER_FALLBACK,
                EventType.CONTAINER_READY
        );
        assertThat(this.events.first(EventType.CONTAINER_OPENING).payload()).containsEntry("pinned", false);
        assertThat(this.events.first(EventType.CONTAINER_FALLBACK).payload().get("reason")).asString().contains("404");
        assertThat(this.events.first(EventType.CONTAINER_READY).payload()).containsEntry("containerId", "cntr_b").containsEntry("reused", false);
        assertThat(this.sessions.find("cntr_a").orElseThrow().status()).isEqualTo(ContainerStatus.LOST);
        assertThat(this.model.turns.getLast().containerId()).isNull();
    }

    @Test
    void codigoChegaEmPedacosAgrupadosEOJuntoEOCodigoInteiro() {
        this.model.then(listener -> codeRun(listener, "cntr_a", ORG_1), pdf("cntr_a", ORG_1));

        this.runner.run(this.request("gere um PDF"));

        List<ConversationEvent> deltas = this.events.events.stream().filter(event -> event.type() == EventType.CODE_DELTA).toList();
        String joined = deltas.stream().map(event -> String.valueOf(event.payload().get("delta"))).reduce("", String::concat);

        assertThat(deltas).hasSize(1);
        assertThat(joined).startsWith("from reportlab").endsWith("c.save()\n");
    }

    @Test
    void falhaDoModeloViraTurnFailedComOMotivo() {
        this.model.thenFail(new IllegalStateException("OPENAI_API_KEY não configurada"));

        this.runner.run(this.request("gere um PDF"));

        assertThat(this.events.types()).containsExactly(EventType.CONTAINER_OPENING, EventType.TURN_FAILED);
        assertThat(this.events.first(EventType.TURN_FAILED).payload().get("reason")).asString().contains("OPENAI_API_KEY");
    }

    private TurnRequest request(String text) {
        return new TurnRequest(
                CONVERSATION,
                UUID.randomUUID(),
                text,
                null,
                List.of()
        );
    }
}
