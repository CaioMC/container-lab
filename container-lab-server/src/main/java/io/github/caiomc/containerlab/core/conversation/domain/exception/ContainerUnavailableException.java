package io.github.caiomc.containerlab.core.conversation.domain.exception;

/**
 * A API não aceitou o container pedido: ele expirou ou foi criado em outra org do proxy.
 */
public class ContainerUnavailableException extends RuntimeException {

    public ContainerUnavailableException(String message) {
        super(message);
    }
}
