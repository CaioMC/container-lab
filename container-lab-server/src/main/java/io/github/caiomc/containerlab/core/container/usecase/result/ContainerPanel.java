package io.github.caiomc.containerlab.core.container.usecase.result;

import java.time.Duration;
import java.util.List;

import io.github.caiomc.containerlab.core.container.domain.model.ContainerSession;

/**
 * Painel lateral: os containers da conversa e o que é preciso para estimar a economia do reuso.
 */
public record ContainerPanel(
        List<ContainerSession> containers,
        Duration idleTimeout,
        double sessionPriceUsd,
        boolean pinDeployment
) {
}
