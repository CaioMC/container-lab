package io.github.caiomc.containerlab.core.container.port.file;

import io.github.caiomc.containerlab.core.container.domain.model.FileDelivery;

/**
 * Bytes do arquivo e o caminho que funcionou para trazê-los.
 */
public record FetchedFile(
        byte[] content,
        FileDelivery delivery
) {
}
