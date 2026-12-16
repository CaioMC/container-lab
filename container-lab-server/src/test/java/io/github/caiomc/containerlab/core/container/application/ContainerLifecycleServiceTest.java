package io.github.caiomc.containerlab.core.container.application;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.caiomc.containerlab.adapters.container.persistence.InMemoryContainerFileRepository;
import io.github.caiomc.containerlab.adapters.container.persistence.InMemoryContainerSessionRepository;
import io.github.caiomc.containerlab.core.container.domain.model.ContainerFile;
import io.github.caiomc.containerlab.core.container.domain.model.ContainerSession;
import io.github.caiomc.containerlab.core.container.domain.model.ContainerStatus;
import io.github.caiomc.containerlab.core.container.domain.model.FileDelivery;
import io.github.caiomc.containerlab.core.container.usecase.command.ChooseContainerCommand;
import io.github.caiomc.containerlab.core.container.usecase.command.UsedContainerCommand;
import io.github.caiomc.containerlab.core.container.usecase.result.ContainerChoice;
import io.github.caiomc.containerlab.support.MutableClock;

import static io.github.caiomc.containerlab.core.container.application.ContainerTestDoubles.CONVERSATION;
import static io.github.caiomc.containerlab.core.container.application.ContainerTestDoubles.NOW;
import static io.github.caiomc.containerlab.core.container.application.ContainerTestDoubles.ORG_1;
import static io.github.caiomc.containerlab.core.container.application.ContainerTestDoubles.SETTINGS;
import static org.assertj.core.api.Assertions.assertThat;

class ContainerLifecycleServiceTest {

    private final MutableClock clock = new MutableClock(NOW);
    private final InMemoryContainerSessionRepository sessions = new InMemoryContainerSessionRepository();
    private final InMemoryContainerFileRepository files = new InMemoryContainerFileRepository();
    private final ContainerTestDoubles.RecordingEvents events = new ContainerTestDoubles.RecordingEvents();
    private final ContainerLifecycleService service = new ContainerLifecycleService(
            this.sessions,
            this.files,
            this.events,
            SETTINGS,
            this.clock
    );

    @Test
    void primeiraExecucaoDaConversaAbreContainerNovo() {
        ContainerChoice choice = this.service.choose(new ChooseContainerCommand(CONVERSATION, null));

        assertThat(choice).isEqualTo(new ContainerChoice.Fresh("primeira execução da conversa"));
    }

    @Test
    void containerVivoEReaproveitadoComRoteamentoFixoNoDeploymentQueOCriou() {
        this.service.used(new UsedContainerCommand(CONVERSATION, "cntr_a", ORG_1));
        this.files.save(this.file("cntr_a", "vendas.pdf"));
        this.clock.advance(Duration.ofMinutes(5));

        ContainerChoice choice = this.service.choose(new ChooseContainerCommand(CONVERSATION, true));

        assertThat(choice).isEqualTo(new ContainerChoice.Reuse("cntr_a", ORG_1, List.of("vendas.pdf")));
    }

    @Test
    void semRoteamentoFixoReaproveitaMasDeixaOProxyEscolherAOrg() {
        this.service.used(new UsedContainerCommand(CONVERSATION, "cntr_a", ORG_1));

        ContainerChoice choice = this.service.choose(new ChooseContainerCommand(CONVERSATION, false));

        assertThat(choice).isInstanceOfSatisfying(ContainerChoice.Reuse.class, reuse -> assertThat(reuse.deployment()).isNull());
    }

    @Test
    void depoisDeVinteMinutosSemUsoExpiraEAbreOutroDizendoPorque() {
        this.service.used(new UsedContainerCommand(CONVERSATION, "cntr_a", ORG_1));
        this.clock.advance(Duration.ofMinutes(21));

        ContainerChoice choice = this.service.choose(new ChooseContainerCommand(CONVERSATION, true));

        assertThat(choice).isInstanceOfSatisfying(ContainerChoice.Fresh.class, fresh -> assertThat(fresh.reason()).contains("cntr_a expirou (20 min sem uso)"));
        assertThat(this.sessions.find("cntr_a").orElseThrow().status()).isEqualTo(ContainerStatus.EXPIRED);
    }

    @Test
    void containerRecusadoPelaApiNaoEReaproveitadoEOMotivoVaiParaOCartao() {
        this.service.used(new UsedContainerCommand(CONVERSATION, "cntr_a", ORG_1));
        this.service.lost("cntr_a", "HTTP 404: Container with id 'cntr_a' not found.");

        ContainerChoice choice = this.service.choose(new ChooseContainerCommand(CONVERSATION, true));

        assertThat(choice).isInstanceOfSatisfying(ContainerChoice.Fresh.class, fresh -> assertThat(fresh.reason()).contains("recusado pela API: HTTP 404"));
    }

    @Test
    void usarDeNovoOMesmoContainerContaReusoEAnunciaNoPainel() {
        this.service.used(new UsedContainerCommand(CONVERSATION, "cntr_a", ORG_1));
        this.clock.advance(Duration.ofMinutes(3));

        ContainerSession session = this.service.used(new UsedContainerCommand(CONVERSATION, "cntr_a", ORG_1));

        assertThat(session.reuses()).isEqualTo(1);
        assertThat(session.expiresAt()).isEqualTo(NOW.plus(Duration.ofMinutes(23)));
        assertThat(this.events.changes).hasSize(2);
    }

    @Test
    void varreduraExpiraSoOsContainersParados() {
        this.service.used(new UsedContainerCommand(CONVERSATION, "cntr_velho", ORG_1));
        this.clock.advance(Duration.ofMinutes(15));
        this.service.used(new UsedContainerCommand(UUID.randomUUID(), "cntr_novo", ORG_1));
        this.clock.advance(Duration.ofMinutes(6));

        assertThat(this.service.expire()).extracting(ContainerSession::containerId).containsExactly("cntr_velho");
        assertThat(this.sessions.find("cntr_novo").orElseThrow().status()).isEqualTo(ContainerStatus.ACTIVE);
    }

    private ContainerFile file(
            String containerId,
            String filename
    ) {
        return new ContainerFile(
                "cfile_" + filename,
                containerId,
                CONVERSATION,
                filename,
                "x".getBytes(StandardCharsets.US_ASCII),
                FileDelivery.BASE64,
                1.0,
                NOW
        );
    }
}
