package io.github.caiomc.containerlab.adapters.container.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code lab.container.*}.
 *
 * @param pinDeployment   padrão do roteamento fixo no proxy (LAB_PIN_DEPLOYMENT)
 * @param janitorInterval de quanto em quanto tempo procurar containers expirados
 */
@ConfigurationProperties(prefix = "lab.container")
public record ContainerProperties(
        Duration idleTimeout,
        boolean pinDeployment,
        double sessionPriceUsd,
        Duration janitorInterval
) {
}
