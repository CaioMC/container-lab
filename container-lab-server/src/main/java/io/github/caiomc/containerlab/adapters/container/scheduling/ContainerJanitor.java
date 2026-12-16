package io.github.caiomc.containerlab.adapters.container.scheduling;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import io.github.caiomc.containerlab.core.container.usecase.ExpireContainersUseCase;

/**
 * Marca como expirados os containers que passaram do tempo de inatividade, para o painel mostrar
 * sem esperar o próximo turno.
 */
@Component
public class ContainerJanitor {

    private final ExpireContainersUseCase expire;

    public ContainerJanitor(ExpireContainersUseCase expire) {
        this.expire = expire;
    }

    @Scheduled(fixedDelayString = "${lab.container.janitor-interval:30s}")
    public void sweep() {
        this.expire.expire();
    }
}
