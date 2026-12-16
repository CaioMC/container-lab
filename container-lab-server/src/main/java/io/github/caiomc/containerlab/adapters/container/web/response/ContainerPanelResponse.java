package io.github.caiomc.containerlab.adapters.container.web.response;

import java.util.List;

/**
 * Corpo de {@code GET /api/conversations/{id}/containers}.
 *
 * @param sessionPriceUsd preço de uma sessão de container de 1 GB, para o painel estimar a economia
 */
public record ContainerPanelResponse(
        long idleTimeoutSeconds,
        double sessionPriceUsd,
        boolean pinDeployment,
        List<ContainerResponse> containers
) {
}
