package io.github.caiomc.containerlab.adapters.conversation.openai.mapper;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.caiomc.containerlab.adapters.shared.openai.ProxyIds;
import io.github.caiomc.containerlab.core.conversation.port.model.dto.GeneratedFile;
import io.github.caiomc.containerlab.core.conversation.port.model.dto.ModelResult;
import io.github.caiomc.containerlab.core.conversation.port.model.dto.ModelUsage;

/**
 * Lê o objeto {@code response} final: texto, arquivos citados ({@code container_file_citation}),
 * container usado e tokens.
 */
public class ResponsesResultParser {

    public ModelResult parse(JsonNode response) {
        StringBuilder text = new StringBuilder();
        List<GeneratedFile> files = new ArrayList<>();
        ProxyIds.Decoded container = new ProxyIds.Decoded(null, null);

        for (JsonNode item : response.path("output")) {
            String type = item.path("type").asText();

            if ("code_interpreter_call".equals(type) && container.rawId() == null) {
                container = ProxyIds.decode(item.path("container_id").asText(null));
            }

            if (!"message".equals(type)) {
                continue;
            }

            for (JsonNode content : item.path("content")) {
                if (!"output_text".equals(content.path("type").asText())) {
                    continue;
                }

                text.append(content.path("text").asText(""));

                for (JsonNode annotation : content.path("annotations")) {
                    if ("container_file_citation".equals(annotation.path("type").asText())) {
                        files.add(
                                new GeneratedFile(
                                        ProxyIds.decode(annotation.path("container_id").asText()).rawId(),
                                        annotation.path("file_id").asText(),
                                        annotation.path("filename").asText()
                                )
                        );
                    }
                }
            }
        }

        JsonNode usage = response.path("usage");

        return new ModelResult(
                text.toString(),
                files,
                new ModelUsage(
                        usage.path("input_tokens").asLong(0),
                        usage.path("output_tokens").asLong(0)
                ),
                container.rawId(),
                container.deployment()
        );
    }
}
