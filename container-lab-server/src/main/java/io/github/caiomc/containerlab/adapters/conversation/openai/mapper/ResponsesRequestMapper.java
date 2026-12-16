package io.github.caiomc.containerlab.adapters.conversation.openai.mapper;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import io.github.caiomc.containerlab.core.conversation.domain.model.ChatMessage;
import io.github.caiomc.containerlab.core.conversation.port.model.dto.ModelTurn;

import static java.util.Objects.nonNull;

/**
 * Monta o {@code POST /responses} com o code interpreter. O histórico vai inteiro no {@code input}
 * (sem {@code previous_response_id}, que depende de cair na mesma org do proxy).
 */
public class ResponsesRequestMapper {

    private final ObjectMapper json;

    public ResponsesRequestMapper(ObjectMapper json) {
        this.json = json;
    }

    /**
     * @param defaultModel usado quando o turno não pede um deployment específico
     */
    public ObjectNode toRequest(
            ModelTurn turn,
            String defaultModel
    ) {
        ObjectNode body = this.json.createObjectNode();

        body.put("model", nonNull(turn.deployment()) ? turn.deployment() : defaultModel);
        body.put("stream", true);
        body.put("instructions", turn.instructions());
        body.putArray("include").add("code_interpreter_call.outputs");

        ArrayNode input = body.putArray("input");

        for (ChatMessage message : turn.history()) {
            input.addObject()
                    .put("role", message.role() == ChatMessage.Role.USER ? "user" : "assistant")
                    .put("content", message.text());
        }

        input.addObject()
                .put("role", "user")
                .put("content", turn.text());

        ObjectNode tool = body.putArray("tools").addObject().put("type", "code_interpreter");

        if (nonNull(turn.containerId())) {
            tool.put("container", turn.containerId());
        } else {
            tool.putObject("container").put("type", "auto");
        }

        return body;
    }
}
