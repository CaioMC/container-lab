package io.github.caiomc.containerlab.core.conversation.application;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.caiomc.containerlab.adapters.conversation.persistence.InMemoryConversationRepository;
import io.github.caiomc.containerlab.adapters.conversation.persistence.InMemoryEventStore;
import io.github.caiomc.containerlab.core.conversation.domain.exception.ConversationNotFoundException;
import io.github.caiomc.containerlab.core.conversation.domain.exception.TurnInProgressException;
import io.github.caiomc.containerlab.core.conversation.domain.model.ChatMessage;
import io.github.caiomc.containerlab.core.conversation.domain.model.Conversation;
import io.github.caiomc.containerlab.core.conversation.domain.model.EventType;
import io.github.caiomc.containerlab.core.conversation.domain.policy.Payloads;
import io.github.caiomc.containerlab.core.conversation.usecase.command.SendMessageCommand;

import static io.github.caiomc.containerlab.core.conversation.application.ContainerFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SendMessageServiceTest {

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final InMemoryConversationRepository repository = new InMemoryConversationRepository();
    private final InMemoryEventStore store = new InMemoryEventStore();
    private final ConversationService conversations = new ConversationService(this.repository, this.clock);
    private final ConversationEventHubService hub = new ConversationEventHubService(this.store, this.conversations, this.clock);
    private final List<TurnRequest> started = new ArrayList<>();
    private final List<Runnable> queued = new ArrayList<>();
    private final SendMessageService service = new SendMessageService(
            this.conversations,
            this.repository,
            this.store,
            this.hub,
            new RecordingRunner(this.started),
            new ConversationSettings(1),
            this.queued::add
    );

    @Test
    void gravaAMensagemDaTituloEEntregaOTurnoComOHistorico() {
        Conversation conversation = this.conversations.create();

        this.hub.publish(conversation.id(), null, EventType.USER_MESSAGE, Payloads.of("text", "antiga"));
        this.hub.publish(conversation.id(), null, EventType.ASSISTANT_MESSAGE, Payloads.of("text", "resposta antiga"));
        this.hub.publish(conversation.id(), null, EventType.USER_MESSAGE, Payloads.of("text", "gere um PDF"));
        this.hub.publish(conversation.id(), null, EventType.ASSISTANT_MESSAGE, Payloads.of("text", "pronto"));

        UUID turnId = this.service.send(new SendMessageCommand(conversation.id(), "agora um Word", true));
        this.queued.getFirst().run();

        assertThat(this.started.getFirst().turnId()).isEqualTo(turnId);
        assertThat(this.started.getFirst().pinDeployment()).isTrue();
        assertThat(this.started.getFirst().history()).containsExactly(
                new ChatMessage(ChatMessage.Role.USER, "gere um PDF"),
                new ChatMessage(ChatMessage.Role.ASSISTANT, "pronto")
        );
        assertThat(this.repository.find(conversation.id()).orElseThrow().title()).isEqualTo("agora um Word");
    }

    @Test
    void umTurnoPorVezNaMesmaConversa() {
        Conversation conversation = this.conversations.create();

        this.service.send(new SendMessageCommand(conversation.id(), "gere um PDF", null));

        assertThatThrownBy(() -> this.service.send(new SendMessageCommand(conversation.id(), "de novo", null)))
                .isInstanceOf(TurnInProgressException.class);

        this.queued.getFirst().run();
        this.service.send(new SendMessageCommand(conversation.id(), "agora pode", null));
    }

    @Test
    void conversaInexistenteNaoComecaTurno() {
        assertThatThrownBy(() -> this.service.send(new SendMessageCommand(UUID.randomUUID(), "oi", null)))
                .isInstanceOf(ConversationNotFoundException.class);
    }

    @Test
    void mensagemVaziaEInvalida() {
        assertThatThrownBy(() -> new SendMessageCommand(UUID.randomUUID(), " ", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Escreva");
    }

    /** O turno de verdade chama o modelo; aqui só registra o pedido. */
    private static final class RecordingRunner extends TurnRunner {

        private final List<TurnRequest> started;

        private RecordingRunner(List<TurnRequest> started) {
            super(null, null, null, null, null, null);
            this.started = started;
        }

        @Override
        public void run(TurnRequest request) {
            this.started.add(request);
        }
    }
}
