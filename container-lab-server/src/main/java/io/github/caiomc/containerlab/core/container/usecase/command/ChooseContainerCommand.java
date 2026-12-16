package io.github.caiomc.containerlab.core.container.usecase.command;

import java.util.UUID;

/**
 * @param pinDeployment pedir ao proxy o mesmo deployment (org) que criou o container; nulo = padrão
 */
public record ChooseContainerCommand(
        UUID conversationId,
        Boolean pinDeployment
) {
}
