package io.github.caiomc.containerlab.core.container.usecase.command;

import java.util.UUID;

public record CollectFileCommand(
        UUID conversationId,
        String containerId,
        String deployment,
        String fileId,
        String filename
) {
}
