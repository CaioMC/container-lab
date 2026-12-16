package io.github.caiomc.containerlab.core.container.domain.model;

/**
 * Como o arquivo gerado saiu do container.
 */
public enum FileDelivery {
    /** {@code GET /containers/{id}/files/{file}/content}: o caminho oficial. */
    DOWNLOAD,
    /** O proxy bloqueia {@code /containers}: o código imprime o arquivo em base64 nos logs. */
    BASE64
}
