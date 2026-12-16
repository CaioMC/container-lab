package io.github.caiomc.containerlab.adapters.conversation.config;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.github.caiomc.containerlab.core.conversation.application.ConversationSettings;

@Configuration
public class ConversationConfig {

    @Bean
    ConversationSettings conversationSettings(ConversationProperties conversation) {
        return new ConversationSettings(conversation.historyTurns());
    }

    /** Cada turno numa thread virtual: o turno passa a maior parte do tempo esperando o modelo. */
    @Bean
    Executor turnExecutor() {
        return Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("turn-", 0).factory());
    }
}
