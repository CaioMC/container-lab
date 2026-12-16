package io.github.caiomc.containerlab.core.container.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ContainerSessionTest {

    private static final Instant NOW = Instant.parse("2026-12-16T12:00:00Z");
    private static final Duration IDLE = Duration.ofMinutes(20);

    @Test
    void abreAtivoComExpiracaoVinteMinutosDepois() {
        ContainerSession session = this.opened();

        assertThat(session.status()).isEqualTo(ContainerStatus.ACTIVE);
        assertThat(session.expiresAt()).isEqualTo(NOW.plus(IDLE));
        assertThat(session.usableAt(NOW.plus(Duration.ofMinutes(19)))).isTrue();
        assertThat(session.usableAt(NOW.plus(IDLE))).isFalse();
    }

    @Test
    void execucaoRenovaORelogioDeInatividade() {
        Instant later = NOW.plus(Duration.ofMinutes(15));

        ContainerSession session = this.opened().executed(later, IDLE);

        assertThat(session.executions()).isEqualTo(1);
        assertThat(session.lastActivityAt()).isEqualTo(later);
        assertThat(session.expiresAt()).isEqualTo(later.plus(IDLE));
    }

    @Test
    void reusoContaSemContarExecucao() {
        ContainerSession session = this.opened().reused(NOW.plusSeconds(60), IDLE);

        assertThat(session.reuses()).isEqualTo(1);
        assertThat(session.executions()).isZero();
    }

    @Test
    void containerExpiradoNaoPodeSerReaproveitado() {
        ContainerSession expired = this.opened().expired();

        assertThat(expired.usableAt(NOW)).isFalse();
        assertThatThrownBy(() -> expired.reused(NOW, IDLE))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("EXPIRED");
    }

    @Test
    void perdidoGuardaOMotivo() {
        ContainerSession lost = this.opened().lost("HTTP 404: Container not found");

        assertThat(lost.status()).isEqualTo(ContainerStatus.LOST);
        assertThat(lost.lostReason()).contains("404");
    }

    private ContainerSession opened() {
        return ContainerSession.opened(
                "cntr_a",
                UUID.randomUUID(),
                "gpt-5.4-mini-openai-org-1",
                NOW,
                IDLE
        );
    }
}
