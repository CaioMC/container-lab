package io.github.caiomc.containerlab.adapters.container.openai;

import java.util.Base64;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import io.github.caiomc.containerlab.adapters.shared.openai.OpenAiHttpClient;
import io.github.caiomc.containerlab.adapters.shared.openai.OpenAiSettings;
import io.github.caiomc.containerlab.core.container.domain.exception.FileUnavailableException;
import io.github.caiomc.containerlab.core.container.domain.model.FileDelivery;
import io.github.caiomc.containerlab.core.container.port.file.ContainerFilePort;
import io.github.caiomc.containerlab.core.container.port.file.FetchedFile;

import static java.util.Objects.nonNull;

/**
 * Traz o arquivo do container em dois passos:
 * <ol>
 *   <li>{@code GET /containers/{id}/files/{file}/content}, o caminho oficial;</li>
 *   <li>se o proxy recusar (a DTA devolve 403 em HTML para todo {@code /containers}), roda no mesmo
 *       container um código que imprime o arquivo em base64 entre marcadores e lê dos logs.</li>
 * </ol>
 * O passo 2 custa uma chamada ao modelo (cerca de 3,5 mil tokens de entrada num PDF de 2 KB).
 */
@Component
public class OpenAiContainerFileAdapter implements ContainerFilePort {

    private static final Logger log = LoggerFactory.getLogger(OpenAiContainerFileAdapter.class);

    private static final Pattern SAFE_NAME = Pattern.compile("[\\w\\-. ()]+");
    private static final String BEGIN = "B64BEGIN";
    private static final String END = "B64END";
    /** O modelo às vezes troca o código por outro (ex.: {@code print("OK")}): até 3 tentativas. */
    private static final int ATTEMPTS = 3;
    private static final String INSTRUCTIONS = """
            Você só executa código. Chame o code interpreter uma vez com o código Python da mensagem, copiado sem \
            nenhuma mudança. Não escreva outro código. Depois responda só: feito.""";

    private final OpenAiHttpClient http;
    private final OpenAiSettings settings;
    private final ObjectMapper json;

    public OpenAiContainerFileAdapter(
            OpenAiHttpClient http,
            OpenAiSettings settings,
            ObjectMapper json
    ) {
        this.http = http;
        this.settings = settings;
        this.json = json;
    }

    @Override
    public FetchedFile fetch(
            String containerId,
            String deployment,
            String fileId,
            String filename
    ) {
        OpenAiHttpClient.BinaryResponse download = this.http.download("/containers/" + containerId + "/files/" + fileId + "/content");

        if (download.ok()) {
            return new FetchedFile(download.body(), FileDelivery.DOWNLOAD);
        }

        log.info("Download de {} recusado (HTTP {} {}); tentando base64 pelos logs", filename, download.status(), download.contentType());

        return new FetchedFile(
                this.viaBase64(
                        containerId,
                        deployment,
                        filename
                ),
                FileDelivery.BASE64
        );
    }

    private byte[] viaBase64(
            String containerId,
            String deployment,
            String filename
    ) {
        if (!SAFE_NAME.matcher(filename).matches()) {
            throw new FileUnavailableException("Nome de arquivo inesperado, não dá para extrair por base64: " + filename);
        }

        String seen = "nenhuma saída";

        for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
            JsonNode response = this.http.post("/responses", this.base64Request(containerId, deployment, filename));

            for (JsonNode item : response.path("output")) {
                for (JsonNode output : item.path("outputs")) {
                    String logs = output.path("logs").asText("");
                    int begin = logs.indexOf(BEGIN);
                    int end = logs.indexOf(END);

                    if (begin >= 0 && end > begin) {
                        return Base64.getDecoder().decode(logs.substring(begin + BEGIN.length(), end).strip());
                    }

                    seen = logs.length() > 200 ? logs.substring(0, 200) + "..." : logs;
                }
            }

            log.warn("Tentativa {} de extrair {} por base64 sem os marcadores: {}", attempt, filename, seen);
        }

        throw new FileUnavailableException("O container não devolveu " + filename + " em base64 (" + seen.strip() + ")");
    }

    /**
     * O arquivo citado pode estar numa subpasta de /mnt/data: procura pelo nome antes de abrir.
     */
    private ObjectNode base64Request(
            String containerId,
            String deployment,
            String filename
    ) {
        ObjectNode body = this.json.createObjectNode();

        body.put("model", nonNull(deployment) ? deployment : this.settings.model());
        body.put("instructions", INSTRUCTIONS);
        body.put("tool_choice", "required");
        body.put("max_output_tokens", 300);
        body.put("input", """
                ```python
                import base64, glob
                path = (glob.glob('/mnt/data/**/%s', recursive=True) or ['/mnt/data/%s'])[0]
                print('%s' + base64.b64encode(open(path, 'rb').read()).decode() + '%s')
                ```""".formatted(filename, filename, BEGIN, END));
        body.putArray("include").add("code_interpreter_call.outputs");
        body.putArray("tools").addObject()
                .put("type", "code_interpreter")
                .put("container", containerId);

        return body;
    }
}
