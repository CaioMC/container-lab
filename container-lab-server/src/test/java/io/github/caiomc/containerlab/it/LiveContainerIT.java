package io.github.caiomc.containerlab.it;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * O roteiro da POC com o proxy de verdade, só com {@code LAB_LIVE=1}: "gere um PDF" e depois "agora
 * um Word com o mesmo conteúdo". Prova que, com roteamento fixo, o segundo turno reaproveita o
 * container do primeiro e que os dois arquivos chegam para download.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LiveContainerIT {

    private static final Map<String, String> ENV = dotenv();

    @LocalServerPort
    private int port;

    private final ObjectMapper json = new ObjectMapper();
    private final List<JsonNode> events = new CopyOnWriteArrayList<>();

    @DynamicPropertySource
    static void live(DynamicPropertyRegistry registry) {
        registry.add("lab.openai.base-url", () -> ENV.getOrDefault("OPENAI_BASE_URL", "https://api.openai.com/v1"));
        registry.add("lab.openai.api-key", () -> ENV.getOrDefault("OPENAI_API_KEY", ""));
        registry.add("lab.openai.model", () -> ENV.getOrDefault("OPENAI_MODEL", "gpt-5.4-mini"));
        registry.add("lab.container.pin-deployment", () -> "true");
        registry.add("lab.conversation.web-origin", () -> "http://localhost:5174");
    }

    @BeforeEach
    void onlyWhenAsked() {
        assumeTrue("1".equals(System.getenv("LAB_LIVE")) && !ENV.getOrDefault("OPENAI_API_KEY", "").isBlank(), "LAB_LIVE=1 e OPENAI_API_KEY no .env");
    }

    @Test
    void segundoTurnoReaproveitaOContainerEOsDoisArquivosChegam() throws Exception {
        String conversation = this.json.readTree(this.post("/api/conversations")).path("id").asText();
        WebSocketSession socket = this.connect(conversation);

        this.say(socket, "gere um PDF com um relatório de vendas fictício");
        JsonNode first = this.await("turn.completed", 1);

        this.say(socket, "agora um Word com o mesmo conteúdo");
        JsonNode second = this.await("turn.completed", 2);

        System.out.println("[ao vivo] turno 1: " + first.path("payload"));
        System.out.println("[ao vivo] turno 2: " + second.path("payload"));
        this.events.stream()
                .filter(event -> event.path("type").asText().startsWith("file.") || "assistant.message".equals(event.path("type").asText()))
                .forEach(event -> System.out.println("[ao vivo] " + event.path("type").asText() + " " + event.path("payload")));
        assertThat(first.path("payload").path("reused").asBoolean()).isFalse();
        assertThat(second.path("payload").path("reused").asBoolean()).isTrue();
        assertThat(second.path("payload").path("containerId").asText()).isEqualTo(first.path("payload").path("containerId").asText());
        assertThat(this.of("file.ready")).extracting(event -> event.path("payload").path("filename").asText())
                .anyMatch(name -> name.endsWith(".pdf"))
                .anyMatch(name -> name.endsWith(".docx"));
        assertThat(this.of("turn.failed")).isEmpty();
    }

    private void say(
            WebSocketSession socket,
            String text
    ) throws IOException {
        socket.sendMessage(new TextMessage("{\"kind\":\"command\",\"id\":\"" + UUID.randomUUID() + "\",\"type\":\"user.message\",\"payload\":{\"text\":\"" + text + "\"}}"));
    }

    private JsonNode await(
            String type,
            int count
    ) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(180);

        while (System.nanoTime() < deadline) {
            List<JsonNode> found = this.of(type);

            if (found.size() >= count) {
                return found.get(count - 1);
            }

            assertThat(this.of("turn.failed")).as("turno falhou").isEmpty();
            Thread.sleep(250);
        }

        throw new AssertionError("Sem " + type + " em 180 s; eventos: " + this.events.stream().map(event -> event.path("type").asText()).distinct().toList());
    }

    private List<JsonNode> of(String type) {
        return this.events.stream().filter(event -> type.equals(event.path("type").asText())).toList();
    }

    private String post(String path) throws IOException, InterruptedException {
        return HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + this.port + path)).POST(HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString()
        ).body();
    }

    private WebSocketSession connect(String conversation) throws Exception {
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();

        headers.setOrigin("http://localhost:5174");

        return new StandardWebSocketClient().execute(
                new TextWebSocketHandler() {
                    @Override
                    protected void handleTextMessage(
                            WebSocketSession session,
                            TextMessage message
                    ) throws IOException {
                        LiveContainerIT.this.events.add(LiveContainerIT.this.json.readTree(message.getPayload()));
                    }
                },
                headers,
                URI.create("ws://127.0.0.1:" + this.port + "/ws/conversations/" + conversation)
        ).get(5, TimeUnit.SECONDS);
    }

    /**
     * Lê o {@code .env} da raiz sem expor nada: só o que o teste usa.
     */
    private static Map<String, String> dotenv() {
        Map<String, String> values = new HashMap<>();
        Path file = Path.of("..", ".env");

        if (!Files.exists(file)) {
            return values;
        }

        try {
            for (String line : Files.readAllLines(file)) {
                int equals = line.indexOf('=');

                if (line.isBlank() || line.startsWith("#") || equals < 0) {
                    continue;
                }

                values.put(line.substring(0, equals).strip(), line.substring(equals + 1).strip());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        return values;
    }
}
