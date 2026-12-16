package io.github.caiomc.containerlab.adapters.conversation.openai;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.github.caiomc.containerlab.adapters.conversation.openai.mapper.CodeInterpreterStreamReader;
import io.github.caiomc.containerlab.adapters.conversation.openai.mapper.ResponsesRequestMapper;
import io.github.caiomc.containerlab.adapters.conversation.openai.mapper.ResponsesResultParser;
import io.github.caiomc.containerlab.adapters.shared.openai.OpenAiHttpClient;
import io.github.caiomc.containerlab.adapters.shared.openai.OpenAiSettings;
import io.github.caiomc.containerlab.adapters.shared.openai.exception.OpenAiApiException;
import io.github.caiomc.containerlab.core.conversation.domain.exception.ContainerUnavailableException;
import io.github.caiomc.containerlab.core.conversation.port.model.CodeModelPort;
import io.github.caiomc.containerlab.core.conversation.port.model.ModelListener;
import io.github.caiomc.containerlab.core.conversation.port.model.dto.ModelResult;
import io.github.caiomc.containerlab.core.conversation.port.model.dto.ModelTurn;

import static java.util.Objects.nonNull;

/**
 * {@code POST /responses} em streaming com a ferramenta {@code code_interpreter}. Quando o turno
 * pede um container e a API responde que ele não existe (expirou ou foi criado na outra org do
 * proxy), lança {@link ContainerUnavailableException} para o turno cair num container novo.
 */
@Component
public class OpenAiCodeInterpreterAdapter implements CodeModelPort {

    private static final String PATH = "/responses";
    private static final Pattern CONTAINER_ERROR = Pattern.compile("(Container [^\"\\\\]+)");

    private final OpenAiHttpClient http;
    private final OpenAiSettings settings;

    private final ResponsesRequestMapper requests;
    private final CodeInterpreterStreamReader reader = new CodeInterpreterStreamReader();
    private final ResponsesResultParser parser = new ResponsesResultParser();

    public OpenAiCodeInterpreterAdapter(
            OpenAiHttpClient http,
            OpenAiSettings settings,
            ObjectMapper json
    ) {
        this.http = http;
        this.settings = settings;
        this.requests = new ResponsesRequestMapper(json);
    }

    @Override
    public ModelResult run(
            ModelTurn turn,
            ModelListener listener
    ) {
        try {
            JsonNode response = this.http.stream(
                    PATH,
                    this.requests.toRequest(turn, this.settings.model()),
                    event -> this.reader.accept(event, listener),
                    stream -> {
                    }
            );

            return this.parser.parse(response);
        } catch (OpenAiApiException e) {
            if (nonNull(turn.containerId()) && this.containerMissing(e)) {
                throw new ContainerUnavailableException(this.reason(e));
            }

            throw e;
        }
    }

    private boolean containerMissing(OpenAiApiException e) {
        String message = e.getMessage().toLowerCase(Locale.ROOT);

        return (e.status() == 404 || e.status() == 400) && message.contains("container");
    }

    private String reason(OpenAiApiException e) {
        Matcher matcher = CONTAINER_ERROR.matcher(e.getMessage());

        return "HTTP " + e.status() + ": " + (matcher.find() ? matcher.group(1) : e.getMessage());
    }
}
