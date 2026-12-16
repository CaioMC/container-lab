package io.github.caiomc.containerlab.adapters.conversation.web.mapper;

import java.util.List;

import org.springframework.stereotype.Component;

import io.github.caiomc.containerlab.adapters.conversation.web.response.ConversationResponse;
import io.github.caiomc.containerlab.core.conversation.domain.model.Conversation;

@Component
public class ConversationWebMapper {

    public ConversationResponse toResponse(Conversation conversation) {
        return new ConversationResponse(
                conversation.id(),
                conversation.title(),
                conversation.createdAt()
        );
    }

    public List<ConversationResponse> toResponses(List<Conversation> conversations) {
        return conversations.stream().map(this::toResponse).toList();
    }
}
