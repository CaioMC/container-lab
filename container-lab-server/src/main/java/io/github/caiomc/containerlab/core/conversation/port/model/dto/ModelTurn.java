package io.github.caiomc.containerlab.core.conversation.port.model.dto;

import java.util.List;

import io.github.caiomc.containerlab.core.conversation.domain.model.ChatMessage;

/**
 * Uma chamada ao modelo com o code interpreter.
 *
 * @param containerId container a reaproveitar; nulo = {@code {"type": "auto"}} (novo)
 * @param deployment  deployment a pedir ao proxy (roteamento fixo); nulo = modelo padrão
 */
public record ModelTurn(
        String instructions,
        List<ChatMessage> history,
        String text,
        String containerId,
        String deployment
) {

    public ModelTurn {
        history = List.copyOf(history);
    }
}
