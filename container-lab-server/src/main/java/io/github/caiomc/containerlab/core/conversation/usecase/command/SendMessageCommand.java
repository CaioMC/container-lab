package io.github.caiomc.containerlab.core.conversation.usecase.command;

import java.util.UUID;

import static java.util.Objects.isNull;

/**
 * @param pinDeployment roteamento fixo neste turno; nulo = padrão da configuração
 */
public record SendMessageCommand(
        UUID conversationId,
        String text,
        Boolean pinDeployment
) {

    public SendMessageCommand {
        if (isNull(text) || text.isBlank()) {
            throw new IllegalArgumentException("Escreva a mensagem");
        }
    }
}
