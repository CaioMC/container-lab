package io.github.caiomc.containerlab.core.container.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static java.util.Objects.isNull;

/**
 * Um container do code interpreter dentro de uma conversa: quando nasceu, quando foi usado pela
 * última vez, quando expira e quantas vezes foi reaproveitado. Imutável; cada uso devolve uma nova
 * instância.
 *
 * @param containerId    id cru da OpenAI ({@code cntr_...}), já sem a codificação do LiteLLM
 * @param deployment     deployment do LiteLLM que criou o container (ex.: gpt-5.4-mini-openai-org-1);
 *                       nulo quando a API é a da OpenAI direta
 * @param executions     chamadas de código rodadas nele (inclusive extrações de arquivo)
 * @param reuses         turnos que encontraram o container vivo e o reaproveitaram
 * @param lostReason     por que a API recusou o reuso (só em {@link ContainerStatus#LOST})
 */
public record ContainerSession(
        String containerId,
        UUID conversationId,
        String deployment,
        ContainerStatus status,
        Instant createdAt,
        Instant lastActivityAt,
        Instant expiresAt,
        int executions,
        int reuses,
        String lostReason
) {

    public ContainerSession {
        if (isNull(containerId) || containerId.isBlank()) {
            throw new IllegalArgumentException("Informe o id do container");
        }

        if (isNull(conversationId) || isNull(status) || isNull(createdAt) || isNull(lastActivityAt) || isNull(expiresAt)) {
            throw new IllegalArgumentException("Sessão de container incompleta: " + containerId);
        }
    }

    public static ContainerSession opened(
            String containerId,
            UUID conversationId,
            String deployment,
            Instant now,
            Duration idleTimeout
    ) {
        return new ContainerSession(
                containerId,
                conversationId,
                deployment,
                ContainerStatus.ACTIVE,
                now,
                now,
                now.plus(idleTimeout),
                0,
                0,
                null
        );
    }

    /** Um turno novo encontrou este container vivo e vai usá-lo. */
    public ContainerSession reused(
            Instant now,
            Duration idleTimeout
    ) {
        this.requireActive();

        return this.with(
                ContainerStatus.ACTIVE,
                now,
                now.plus(idleTimeout),
                this.executions,
                this.reuses + 1,
                null
        );
    }

    /** Rodou código no container: renova o relógio de inatividade. */
    public ContainerSession executed(
            Instant now,
            Duration idleTimeout
    ) {
        this.requireActive();

        return this.with(
                ContainerStatus.ACTIVE,
                now,
                now.plus(idleTimeout),
                this.executions + 1,
                this.reuses,
                null
        );
    }

    public ContainerSession expired() {
        this.requireActive();

        return this.with(
                ContainerStatus.EXPIRED,
                this.lastActivityAt,
                this.expiresAt,
                this.executions,
                this.reuses,
                null
        );
    }

    public ContainerSession lost(String reason) {
        return this.with(
                ContainerStatus.LOST,
                this.lastActivityAt,
                this.expiresAt,
                this.executions,
                this.reuses,
                reason
        );
    }

    /** Ainda dá para mandar este container no próximo turno. */
    public boolean usableAt(Instant now) {
        return this.status.isActive() && now.isBefore(this.expiresAt);
    }

    private ContainerSession with(
            ContainerStatus status,
            Instant lastActivityAt,
            Instant expiresAt,
            int executions,
            int reuses,
            String lostReason
    ) {
        return new ContainerSession(
                this.containerId,
                this.conversationId,
                this.deployment,
                status,
                this.createdAt,
                lastActivityAt,
                expiresAt,
                executions,
                reuses,
                lostReason
        );
    }

    private void requireActive() {
        if (!this.status.isActive()) {
            throw new IllegalStateException("O container " + this.containerId + " está " + this.status + ", não dá para usá-lo");
        }
    }
}
