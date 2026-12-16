package io.github.caiomc.containerlab.core.conversation.application;

import java.util.List;
import java.util.UUID;

import io.github.caiomc.containerlab.core.conversation.domain.model.ChatMessage;

/**
 * @param pinDeployment roteamento fixo; nulo = padrão da configuração
 * @param history       falas anteriores, da mais antiga para a mais recente
 */
public record TurnRequest(
        UUID conversationId,
        UUID turnId,
        String text,
        Boolean pinDeployment,
        List<ChatMessage> history
) {

    public TurnRequest {
        history = List.copyOf(history);
    }
}
