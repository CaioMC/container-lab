package io.github.caiomc.containerlab.adapters.container.openai;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.github.caiomc.containerlab.adapters.shared.openai.OpenAiHttpClient;
import io.github.caiomc.containerlab.adapters.shared.openai.OpenAiSettings;
import io.github.caiomc.containerlab.core.container.domain.exception.FileUnavailableException;
import io.github.caiomc.containerlab.core.container.domain.model.FileDelivery;
import io.github.caiomc.containerlab.core.container.port.file.FetchedFile;
import io.github.caiomc.containerlab.support.FakeOpenAi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OpenAiContainerFileAdapterTest {

    private static final String FORBIDDEN = "<!doctype html><meta charset=\"utf-8\"><title>403</title>";
    private static final String CONTENT_ROUTE = "GET /v1/containers/cntr_a/files/cfile_1/content";

    private final FakeOpenAi openAi = new FakeOpenAi();
    private final ObjectMapper json = new ObjectMapper();
    private final OpenAiSettings settings = new OpenAiSettings(this.openAi.baseUrl(), "chave-de-teste", "gpt-5.4-mini", Duration.ofSeconds(10));
    private final OpenAiContainerFileAdapter adapter = new OpenAiContainerFileAdapter(
            new OpenAiHttpClient(this.settings, this.json),
            this.settings,
            this.json
    );

    @AfterEach
    void stop() {
        this.openAi.close();
    }

    @Test
    void downloadOficialQuandoOProxyDeixa() {
        this.openAi.reply(CONTENT_ROUTE, 200, "application/pdf", "%PDF-1.4");

        FetchedFile file = this.adapter.fetch("cntr_a", null, "cfile_1", "vendas.pdf");

        assertThat(file.delivery()).isEqualTo(FileDelivery.DOWNLOAD);
        assertThat(new String(file.content(), StandardCharsets.US_ASCII)).isEqualTo("%PDF-1.4");
    }

    @Test
    void proxyComForbidden403CaiNoBase64PelosLogsNoMesmoDeployment() {
        String b64 = Base64.getEncoder().encodeToString("%PDF-1.4 relatório".getBytes(StandardCharsets.UTF_8));

        this.openAi.reply(CONTENT_ROUTE, 403, "text/html; charset=UTF-8", FORBIDDEN);
        this.openAi.reply("POST /v1/responses", 200, "application/json", this.response("B64BEGIN" + b64 + "B64END\\n"));

        FetchedFile file = this.adapter.fetch("cntr_a", "gpt-5.4-mini-openai-org-2", "cfile_1", "vendas.pdf");

        assertThat(file.delivery()).isEqualTo(FileDelivery.BASE64);
        assertThat(new String(file.content(), StandardCharsets.UTF_8)).isEqualTo("%PDF-1.4 relatório");
        assertThat(this.openAi.requests.getLast())
                .contains("\"model\":\"gpt-5.4-mini-openai-org-2\"", "\"container\":\"cntr_a\"", "/mnt/data/**/vendas.pdf");
    }

    @Test
    void semMarcadoresTentaTresVezesEDesisteMostrandoOsLogs() {
        this.openAi.reply(CONTENT_ROUTE, 403, "text/html", FORBIDDEN);
        this.openAi.reply("POST /v1/responses", 200, "application/json", this.response("FileNotFoundError: vendas.pdf"));

        assertThatThrownBy(() -> this.adapter.fetch("cntr_a", null, "cfile_1", "vendas.pdf"))
                .isInstanceOf(FileUnavailableException.class)
                .hasMessageContaining("FileNotFoundError");
        assertThat(this.openAi.requests).filteredOn(request -> request.startsWith("POST")).hasSize(3);
    }

    @Test
    void nomeEstranhoNaoViraCodigo() {
        this.openAi.reply(CONTENT_ROUTE, 403, "text/html", FORBIDDEN);

        assertThatThrownBy(() -> this.adapter.fetch("cntr_a", null, "cfile_1", "x'); import os; ('"))
                .isInstanceOf(FileUnavailableException.class);
    }

    private String response(String logs) {
        return """
                {"id":"resp_1","status":"completed","output":[
                  {"type":"code_interpreter_call","id":"ci_1","status":"completed","outputs":[{"type":"logs","logs":"%s"}]},
                  {"type":"message","content":[{"type":"output_text","text":"OK","annotations":[]}]}
                ]}""".formatted(logs);
    }
}
