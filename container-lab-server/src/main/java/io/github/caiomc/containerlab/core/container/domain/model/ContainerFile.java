package io.github.caiomc.containerlab.core.container.domain.model;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static java.util.Objects.isNull;

/**
 * Arquivo gerado no container ({@code /mnt/data}) e já trazido para o servidor, pronto para baixar.
 *
 * @param fileId   id da OpenAI ({@code cfile_...}), vindo da anotação {@code container_file_citation}
 * @param seconds  quanto levou para trazer o arquivo
 */
public record ContainerFile(
        String fileId,
        String containerId,
        UUID conversationId,
        String filename,
        byte[] content,
        FileDelivery delivery,
        double seconds,
        Instant createdAt
) {

    private static final Map<String, String> TYPES = Map.of(
            "pdf", "application/pdf",
            "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "csv", "text/csv",
            "txt", "text/plain",
            "png", "image/png",
            "json", "application/json"
    );

    public ContainerFile {
        if (isNull(fileId) || isNull(filename) || isNull(content) || isNull(delivery)) {
            throw new IllegalArgumentException("Arquivo do container incompleto: " + filename);
        }
    }

    public String contentType() {
        int dot = this.filename.lastIndexOf('.');
        String extension = dot < 0 ? "" : this.filename.substring(dot + 1).toLowerCase(Locale.ROOT);

        return TYPES.getOrDefault(extension, "application/octet-stream");
    }

    public int size() {
        return this.content.length;
    }
}
