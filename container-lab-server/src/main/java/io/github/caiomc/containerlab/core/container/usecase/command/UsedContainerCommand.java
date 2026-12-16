package io.github.caiomc.containerlab.core.container.usecase.command;

import java.util.UUID;

/**
 * O turno recebeu este container da API (novo ou o mesmo que pediu).
 *
 * @param deployment deployment que atendeu; nulo na API da OpenAI direta
 */
public record UsedContainerCommand(
        UUID conversationId,
        String containerId,
        String deployment
) {
}
