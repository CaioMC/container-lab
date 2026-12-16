package io.github.caiomc.containerlab.core.conversation.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import io.github.caiomc.containerlab.core.conversation.domain.model.ConversationEvent;
import io.github.caiomc.containerlab.core.conversation.domain.model.EventType;
import io.github.caiomc.containerlab.core.conversation.port.model.CodeModelPort;
import io.github.caiomc.containerlab.core.conversation.port.model.ModelListener;
import io.github.caiomc.containerlab.core.conversation.port.model.dto.ModelResult;
import io.github.caiomc.containerlab.core.conversation.port.model.dto.ModelTurn;
import io.github.caiomc.containerlab.core.conversation.usecase.PublishEventUseCase;

import static java.util.Objects.isNull;

final class ConversationTestDoubles {

    private ConversationTestDoubles() {
    }

    /** Guarda os eventos publicados, numerados como o hub faria. */
    static final class RecordingPublisher implements PublishEventUseCase {

        final List<ConversationEvent> events = new CopyOnWriteArrayList<>();

        @Override
        public synchronized ConversationEvent publish(
                UUID conversationId,
                UUID turnId,
                EventType type,
                Map<String, Object> payload
        ) {
            ConversationEvent event = new ConversationEvent(
                    this.events.size() + 1L,
                    conversationId,
                    turnId,
                    type,
                    ContainerFixtures.NOW,
                    payload
            );

            this.events.add(event);

            return event;
        }

        List<EventType> types() {
            return this.events.stream().map(ConversationEvent::type).filter(type -> type != EventType.CONTAINER_UPDATED).toList();
        }

        ConversationEvent first(EventType type) {
            return this.events.stream().filter(event -> event.type() == type).findFirst().orElseThrow();
        }
    }

    /**
     * Modelo roteirizado: cada chamada consome o próximo passo (falha ou roteiro do stream + resultado).
     */
    static final class ScriptedModel implements CodeModelPort {

        final List<ModelTurn> turns = new CopyOnWriteArrayList<>();
        private final List<Step> steps = new ArrayList<>();

        ScriptedModel then(
                Consumer<ModelListener> stream,
                ModelResult result
        ) {
            this.steps.add(new Step(stream, result, null));

            return this;
        }

        ScriptedModel thenFail(RuntimeException failure) {
            this.steps.add(new Step(null, null, failure));

            return this;
        }

        @Override
        public ModelResult run(
                ModelTurn turn,
                ModelListener listener
        ) {
            this.turns.add(turn);

            Step step = this.steps.removeFirst();

            if (!isNull(step.failure())) {
                throw step.failure();
            }

            step.stream().accept(listener);

            return step.result();
        }

        private record Step(
                Consumer<ModelListener> stream,
                ModelResult result,
                RuntimeException failure
        ) {
        }
    }
}
