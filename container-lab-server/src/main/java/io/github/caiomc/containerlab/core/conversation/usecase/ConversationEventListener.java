package io.github.caiomc.containerlab.core.conversation.usecase;

import io.github.caiomc.containerlab.core.conversation.domain.model.ConversationEvent;

public interface ConversationEventListener {

    void onEvent(ConversationEvent event);
}
