package io.github.caiomc.containerlab.adapters.conversation.web.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.github.caiomc.containerlab.adapters.conversation.web.mapper.ConversationWebMapper;
import io.github.caiomc.containerlab.adapters.conversation.web.response.ConversationResponse;
import io.github.caiomc.containerlab.core.conversation.usecase.CreateConversationUseCase;
import io.github.caiomc.containerlab.core.conversation.usecase.ListConversationsUseCase;

/** API REST das conversas; o resto (mensagens, eventos) passa pelo WebSocket. */
@RestController
@RequestMapping("/api/conversations")
public class ConversationController {

    private final CreateConversationUseCase create;
    private final ListConversationsUseCase list;

    private final ConversationWebMapper mapper;

    public ConversationController(
            CreateConversationUseCase create,
            ListConversationsUseCase list,
            ConversationWebMapper mapper
    ) {
        this.create = create;
        this.list = list;
        this.mapper = mapper;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ConversationResponse create() {
        return this.mapper.toResponse(this.create.create());
    }

    @GetMapping
    public List<ConversationResponse> list() {
        return this.mapper.toResponses(this.list.list());
    }
}
