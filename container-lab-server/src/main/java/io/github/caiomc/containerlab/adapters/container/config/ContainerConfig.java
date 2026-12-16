package io.github.caiomc.containerlab.adapters.container.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.github.caiomc.containerlab.core.container.application.ContainerSettings;

@Configuration
public class ContainerConfig {

    @Bean
    ContainerSettings containerSettings(ContainerProperties container) {
        return new ContainerSettings(
                container.idleTimeout(),
                container.pinDeployment(),
                container.sessionPriceUsd()
        );
    }
}
