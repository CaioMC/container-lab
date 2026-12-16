package io.github.caiomc.containerlab.core.conversation.usecase;

import java.util.List;

import io.github.caiomc.containerlab.core.conversation.domain.model.Conversation;

public interface ListConversationsUseCase {

    /** Da mais recente para a mais antiga. */
    List<Conversation> list();
}
