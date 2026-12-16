package io.github.caiomc.containerlab.core.conversation.domain.model;

import java.time.Instant;
import java.util.UUID;

import static java.util.Objects.isNull;

/**
 * Uma conversa do laboratório. Sem dono nem banco: vive na memória do servidor.
 */
public record Conversation(
        UUID id,
        String title,
        Instant createdAt
) {

    private static final String DEFAULT_TITLE = "Nova conversa";
    private static final int TITLE_LIMIT = 60;

    public Conversation {
        if (isNull(id) || isNull(createdAt)) {
            throw new IllegalArgumentException("Conversa incompleta");
        }

        title = isNull(title) || title.isBlank() ? DEFAULT_TITLE : title.strip();
    }

    public static Conversation create(Instant now) {
        return new Conversation(
                UUID.randomUUID(),
                null,
                now
        );
    }

    /** A primeira mensagem vira o título. */
    public Conversation titledBy(String message) {
        if (!DEFAULT_TITLE.equals(this.title)) {
            return this;
        }

        String line = message.strip().lines().findFirst().orElse("");

        return new Conversation(
                this.id,
                line.length() > TITLE_LIMIT ? line.substring(0, TITLE_LIMIT) + "…" : line,
                this.createdAt
        );
    }
}
