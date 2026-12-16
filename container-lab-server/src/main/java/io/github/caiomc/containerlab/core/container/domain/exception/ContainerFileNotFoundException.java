package io.github.caiomc.containerlab.core.container.domain.exception;

public class ContainerFileNotFoundException extends RuntimeException {

    public ContainerFileNotFoundException(String fileId) {
        super("Arquivo não encontrado: " + fileId);
    }
}
