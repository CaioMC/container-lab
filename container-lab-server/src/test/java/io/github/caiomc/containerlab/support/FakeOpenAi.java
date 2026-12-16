package io.github.caiomc.containerlab.support;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpServer;

/**
 * Servidor HTTP do JDK que imita o proxy: cada rota ({@code "POST /v1/responses"}) devolve uma
 * resposta fixa, em geral capturada do proxy de verdade (src/test/resources/openai).
 */
public final class FakeOpenAi implements AutoCloseable {

    public final List<String> requests = new CopyOnWriteArrayList<>();

    private final HttpServer server;
    private final Map<String, Reply> replies = new ConcurrentHashMap<>();

    public FakeOpenAi() {
        try {
            this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        this.server.createContext("/", exchange -> {
            String route = exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath();
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Reply reply = this.replies.getOrDefault(route, new Reply(404, "application/json", "{\"error\":{\"message\":\"rota não roteirizada\"}}".getBytes(StandardCharsets.UTF_8)));

            this.requests.add(route + " " + body);
            exchange.getResponseHeaders().add("Content-Type", reply.contentType());
            exchange.sendResponseHeaders(reply.status(), reply.body().length);

            try (OutputStream out = exchange.getResponseBody()) {
                out.write(reply.body());
            }
        });
        this.server.start();
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + this.server.getAddress().getPort() + "/v1";
    }

    public FakeOpenAi reply(
            String route,
            int status,
            String contentType,
            String body
    ) {
        this.replies.put(route, new Reply(status, contentType, body.getBytes(StandardCharsets.UTF_8)));

        return this;
    }

    public static String resource(String path) {
        try (InputStream in = FakeOpenAi.class.getResourceAsStream("/" + path)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void close() {
        this.server.stop(0);
    }

    private record Reply(
            int status,
            String contentType,
            byte[] body
    ) {
    }
}
