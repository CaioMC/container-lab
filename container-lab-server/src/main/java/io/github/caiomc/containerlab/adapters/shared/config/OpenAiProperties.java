package io.github.caiomc.containerlab.adapters.shared.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code lab.openai.*}, preenchido por OPENAI_* do ambiente ou do .env.
 *
 * @param apiKey vazia = o servidor sobe, mas os turnos falham pedindo a chave
 */
@ConfigurationProperties(prefix = "lab.openai")
public record OpenAiProperties(
        String baseUrl,
        String apiKey,
        String model,
        Duration timeout
) {
}
