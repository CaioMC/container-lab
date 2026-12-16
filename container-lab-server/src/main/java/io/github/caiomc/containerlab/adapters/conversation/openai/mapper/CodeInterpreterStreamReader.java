package io.github.caiomc.containerlab.adapters.conversation.openai.mapper;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.caiomc.containerlab.adapters.shared.openai.ProxyIds;
import io.github.caiomc.containerlab.core.conversation.port.model.ModelListener;

/**
 * Traduz os eventos SSE da Responses API em chamadas ao {@link ModelListener}. Medido no proxy
 * (docs/achados.md): o código chega em pedaços ({@code response.code_interpreter_call_code.delta}),
 * mas os logs só chegam inteiros no {@code response.output_item.done}.
 */
public class CodeInterpreterStreamReader {

    private static final String CODE_CALL = "code_interpreter_call";

    public void accept(
            JsonNode event,
            ModelListener listener
    ) {
        JsonNode item = event.path("item");

        switch (event.path("type").asText()) {
            case "response.output_item.added" -> {
                if (CODE_CALL.equals(item.path("type").asText())) {
                    ProxyIds.Decoded container = ProxyIds.decode(item.path("container_id").asText(null));

                    listener.onContainer(container.rawId(), container.deployment());
                    listener.onCodeStarted(item.path("id").asText());
                }
            }
            case "response.code_interpreter_call_code.delta" -> listener.onCodeDelta(
                    event.path("item_id").asText(),
                    event.path("delta").asText("")
            );
            case "response.code_interpreter_call_code.done" -> listener.onCodeDone(
                    event.path("item_id").asText(),
                    event.path("code").asText("")
            );
            case "response.code_interpreter_call.interpreting" -> listener.onCodeRunning(event.path("item_id").asText());
            case "response.output_item.done" -> {
                if (CODE_CALL.equals(item.path("type").asText())) {
                    listener.onCodeCompleted(
                            item.path("id").asText(),
                            item.path("status").asText(),
                            this.logs(item)
                    );
                }
            }
            case "response.output_text.delta" -> listener.onTextDelta(event.path("delta").asText(""));
            default -> {
            }
        }
    }

    private List<String> logs(JsonNode item) {
        List<String> logs = new ArrayList<>();

        for (JsonNode output : item.path("outputs")) {
            if ("logs".equals(output.path("type").asText())) {
                logs.add(output.path("logs").asText(""));
            }
        }

        return logs;
    }
}
