package io.github.caiomc.containerlab.core.conversation.port.model;

import io.github.caiomc.containerlab.core.conversation.port.model.dto.ModelResult;
import io.github.caiomc.containerlab.core.conversation.port.model.dto.ModelTurn;

/**
 * O modelo com a ferramenta {@code code_interpreter} (Responses API).
 */
public interface CodeModelPort {

    /**
     * @throws io.github.caiomc.containerlab.core.conversation.domain.exception.ContainerUnavailableException se o container pedido
     *         não existe para quem atendeu (expirou ou é de outra org)
     */
    ModelResult run(
            ModelTurn turn,
            ModelListener listener
    );
}
