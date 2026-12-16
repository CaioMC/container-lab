package io.github.caiomc.containerlab.core.conversation.port.model;

import java.util.List;

/**
 * O que o modelo vai contando em stream durante a chamada.
 */
public interface ModelListener {

    /** O code interpreter recebeu um container (id cru e deployment que atendeu). */
    void onContainer(
            String containerId,
            String deployment
    );

    void onCodeStarted(String itemId);

    void onCodeDelta(
            String itemId,
            String delta
    );

    void onCodeDone(
            String itemId,
            String code
    );

    /** O código está rodando no container. */
    void onCodeRunning(String itemId);

    void onCodeCompleted(
            String itemId,
            String status,
            List<String> logs
    );

    void onTextDelta(String delta);
}
