package io.github.caiomc.containerlab.core.container.usecase.result;

import java.util.List;

/**
 * O que mandar no {@code container} do code interpreter neste turno.
 */
public sealed interface ContainerChoice {

    /**
     * Reaproveitar um container vivo.
     *
     * @param deployment deployment a pedir ao proxy; nulo = sem roteamento fixo (o proxy escolhe a org)
     * @param files      arquivos que o container já tem em /mnt/data
     */
    record Reuse(
            String containerId,
            String deployment,
            List<String> files
    ) implements ContainerChoice {

        public Reuse {
            files = List.copyOf(files);
        }
    }

    /**
     * Container novo ({@code {"type": "auto"}}).
     *
     * @param reason por que não reaproveitou (vai para o cartão)
     */
    record Fresh(String reason) implements ContainerChoice {
    }
}
