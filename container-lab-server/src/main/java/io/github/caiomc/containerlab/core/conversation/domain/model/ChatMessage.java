package io.github.caiomc.containerlab.core.conversation.domain.model;

/**
 * Uma fala do histórico mandado ao modelo.
 */
public record ChatMessage(
        Role role,
        String text
) {

    public enum Role {
        USER,
        ASSISTANT
    }
}
