package io.github.caiomc.containerlab.core.conversation.application;

/**
 * @param historyTurns quantos turnos anteriores (pergunta + resposta) vão no input do modelo
 */
public record ConversationSettings(int historyTurns) {

    public ConversationSettings {
        if (historyTurns < 0) {
            throw new IllegalArgumentException("O histórico não pode ser negativo (lab.conversation.history-turns)");
        }
    }
}
