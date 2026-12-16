package io.github.caiomc.containerlab.core.container.application;

import java.time.Duration;

import static java.util.Objects.isNull;

/**
 * Regras dos containers, já sem nada de Spring.
 *
 * @param idleTimeout      depois disso sem uso a OpenAI descarta o container (20 min)
 * @param pinDeployment    padrão do roteamento fixo quando a mensagem não diz
 * @param sessionPriceUsd  preço de uma sessão de container de 1 GB, para estimar a economia
 */
public record ContainerSettings(
        Duration idleTimeout,
        boolean pinDeployment,
        double sessionPriceUsd
) {

    public ContainerSettings {
        if (isNull(idleTimeout) || idleTimeout.isNegative() || idleTimeout.isZero()) {
            throw new IllegalArgumentException("O tempo de inatividade do container precisa ser positivo (lab.container.idle-timeout)");
        }

        if (sessionPriceUsd < 0) {
            throw new IllegalArgumentException("O preço da sessão de container não pode ser negativo (lab.container.session-price-usd)");
        }
    }
}
