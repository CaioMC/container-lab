package io.github.caiomc.containerlab.core.container.domain.exception;

/**
 * Nenhuma forma de trazer o arquivo funcionou (download bloqueado e base64 sem resultado).
 */
public class FileUnavailableException extends RuntimeException {

    public FileUnavailableException(String message) {
        super(message);
    }
}
