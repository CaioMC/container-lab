package io.github.caiomc.containerlab.core.conversation.port.model.dto;

public record ModelUsage(
        long inputTokens,
        long outputTokens
) {

    public static ModelUsage none() {
        return new ModelUsage(0, 0);
    }
}
