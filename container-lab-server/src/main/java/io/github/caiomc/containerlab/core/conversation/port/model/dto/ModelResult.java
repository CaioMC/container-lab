package io.github.caiomc.containerlab.core.conversation.port.model.dto;

import java.util.List;

/**
 * @param containerId container usado (id cru); nulo se o modelo não rodou código
 * @param deployment  deployment que atendeu; nulo na API da OpenAI direta
 */
public record ModelResult(
        String text,
        List<GeneratedFile> files,
        ModelUsage usage,
        String containerId,
        String deployment
) {

    public ModelResult {
        files = List.copyOf(files);
    }
}
