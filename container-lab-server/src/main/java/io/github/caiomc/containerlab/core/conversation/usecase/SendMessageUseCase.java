package io.github.caiomc.containerlab.core.conversation.usecase;

import java.util.UUID;

import io.github.caiomc.containerlab.core.conversation.usecase.command.SendMessageCommand;

public interface SendMessageUseCase {

    /**
     * Grava a mensagem e começa o turno em segundo plano; o andamento chega pelos eventos.
     *
     * @return o id do turno
     */
    UUID send(SendMessageCommand command);
}
