package io.github.caiomc.containerlab.core.container.port.file;

/**
 * Traz um arquivo de {@code /mnt/data} do container para o servidor.
 */
public interface ContainerFilePort {

    /**
     * @param deployment deployment que criou o container (fixa o roteamento); nulo = modelo padrão
     * @throws io.github.caiomc.containerlab.core.container.domain.exception.FileUnavailableException se nenhum caminho funcionar
     */
    FetchedFile fetch(
            String containerId,
            String deployment,
            String fileId,
            String filename
    );
}
