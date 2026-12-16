package io.github.caiomc.containerlab.adapters.conversation.openai;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.github.caiomc.containerlab.adapters.shared.openai.OpenAiHttpClient;
import io.github.caiomc.containerlab.adapters.shared.openai.OpenAiSettings;
import io.github.caiomc.containerlab.adapters.shared.openai.exception.OpenAiApiException;
import io.github.caiomc.containerlab.core.conversation.domain.exception.ContainerUnavailableException;
import io.github.caiomc.containerlab.core.conversation.domain.model.ChatMessage;
import io.github.caiomc.containerlab.core.conversation.port.model.ModelListener;
import io.github.caiomc.containerlab.core.conversation.port.model.dto.ModelResult;
import io.github.caiomc.containerlab.core.conversation.port.model.dto.ModelTurn;
import io.github.caiomc.containerlab.support.FakeOpenAi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OpenAiCodeInterpreterAdapterTest {

    private static final String RAW = "cntr_6b22749d20848193a0d77f69cd040c5308967c29b2acdc4b";
    private static final String NOT_FOUND = """
            {"error":{"message":"litellm.BadRequestError: OpenAIException - {\\n  \\"error\\": {\\n    \\"message\\": \\"Container with id 'cntr_x' not found.\\",\\n    \\"type\\": \\"invalid_request_error\\"}}","type":null,"param":null,"code":"404"}}""";

    /** Resposta real do proxy 21 min depois do último uso (docs/sonda/relatorio_expiracao.json). */
    private static final String EXPIRED = """
            {"error":{"message":"litellm.BadRequestError: OpenAIException - {\\n  \\"error\\": {\\n    \\"message\\": \\"Container is expired.\\",\\n    \\"type\\": \\"invalid_request_error\\"}}","type":null,"param":null,"code":"400"}}""";

    private final FakeOpenAi openAi = new FakeOpenAi();
    private final ObjectMapper json = new ObjectMapper();
    private final OpenAiSettings settings = new OpenAiSettings(this.openAi.baseUrl(), "chave-de-teste", "gpt-5.4-mini", Duration.ofSeconds(10));
    private final OpenAiCodeInterpreterAdapter adapter = new OpenAiCodeInterpreterAdapter(
            new OpenAiHttpClient(this.settings, this.json),
            this.settings,
            this.json
    );
    private final Recorder listener = new Recorder();

    @AfterEach
    void stop() {
        this.openAi.close();
    }

    @Test
    void leOStreamRealDoProxyEDevolveContainerCruDeploymentEArquivo() {
        this.openAi.reply("POST /v1/responses", 200, "text/event-stream", FakeOpenAi.resource("openai/stream-pdf.sse"));

        ModelResult result = this.adapter.run(this.turn(null, null), this.listener);

        assertThat(this.listener.calls).startsWith("container " + RAW + " gpt-5.4-mini-openai-org-1", "started");
        assertThat(this.listener.calls).contains("done", "running", "completed completed [ok\n]");
        assertThat(this.listener.code.toString()).contains("/mnt/data/mini.pdf");
        assertThat(result.containerId()).isEqualTo(RAW);
        assertThat(result.deployment()).isEqualTo("gpt-5.4-mini-openai-org-1");
        assertThat(result.text()).contains("sandbox:/mnt/data/mini.pdf");
        assertThat(result.files()).extracting(file -> file.containerId() + "/" + file.fileId() + "/" + file.filename())
                .contains(RAW + "/cfile_6b22749f117c819189358757dd3e198b/mini.pdf");
        assertThat(this.openAi.requests.getFirst()).contains("\"container\":{\"type\":\"auto\"}", "\"model\":\"gpt-5.4-mini\"", "\"stream\":true");
    }

    @Test
    void reusoComRoteamentoFixoMandaIdCruEODeploymentComoModelo() {
        this.openAi.reply("POST /v1/responses", 200, "text/event-stream", FakeOpenAi.resource("openai/stream-pdf.sse"));

        this.adapter.run(this.turn(RAW, "gpt-5.4-mini-openai-org-1"), this.listener);

        assertThat(this.openAi.requests.getFirst())
                .contains("\"container\":\"" + RAW + "\"", "\"model\":\"gpt-5.4-mini-openai-org-1\"")
                .contains("\"role\":\"assistant\",\"content\":\"pronto\"");
    }

    @Test
    void containerDeOutraOrgViraContainerUnavailableComOMotivoLimpo() {
        this.openAi.reply("POST /v1/responses", 404, "application/json", NOT_FOUND);

        assertThatThrownBy(() -> this.adapter.run(this.turn("cntr_x", null), this.listener))
                .isInstanceOf(ContainerUnavailableException.class)
                .hasMessage("HTTP 404: Container with id 'cntr_x' not found.");
    }

    @Test
    void containerExpiradoTambemViraContainerUnavailable() {
        this.openAi.reply("POST /v1/responses", 400, "application/json", EXPIRED);

        assertThatThrownBy(() -> this.adapter.run(this.turn("cntr_x", "gpt-5.4-mini-openai-org-1"), this.listener))
                .isInstanceOf(ContainerUnavailableException.class)
                .hasMessage("HTTP 400: Container is expired.");
    }

    @Test
    void erroSemContainerPedidoNaoEFallback() {
        this.openAi.reply("POST /v1/responses", 404, "application/json", NOT_FOUND);

        assertThatThrownBy(() -> this.adapter.run(this.turn(null, null), this.listener)).isInstanceOf(OpenAiApiException.class);
    }

    private ModelTurn turn(
            String containerId,
            String deployment
    ) {
        return new ModelTurn(
                "instruções",
                List.of(new ChatMessage(ChatMessage.Role.ASSISTANT, "pronto")),
                "gere um PDF",
                containerId,
                deployment
        );
    }

    private static final class Recorder implements ModelListener {

        final List<String> calls = new CopyOnWriteArrayList<>();
        final StringBuilder code = new StringBuilder();

        @Override
        public void onContainer(
                String containerId,
                String deployment
        ) {
            this.calls.add("container " + containerId + " " + deployment);
        }

        @Override
        public void onCodeStarted(String itemId) {
            this.calls.add("started");
        }

        @Override
        public void onCodeDelta(
                String itemId,
                String delta
        ) {
            this.code.append(delta);
        }

        @Override
        public void onCodeDone(
                String itemId,
                String code
        ) {
            this.calls.add("done");
        }

        @Override
        public void onCodeRunning(String itemId) {
            this.calls.add("running");
        }

        @Override
        public void onCodeCompleted(
                String itemId,
                String status,
                List<String> logs
        ) {
            this.calls.add("completed " + status + " " + logs);
        }

        @Override
        public void onTextDelta(String delta) {
        }
    }
}
