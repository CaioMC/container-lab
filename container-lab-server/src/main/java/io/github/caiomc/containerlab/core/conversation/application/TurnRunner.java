package io.github.caiomc.containerlab.core.conversation.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import io.github.caiomc.containerlab.core.container.domain.model.ContainerFile;
import io.github.caiomc.containerlab.core.container.domain.model.ContainerSession;
import io.github.caiomc.containerlab.core.container.usecase.ChooseContainerUseCase;
import io.github.caiomc.containerlab.core.container.usecase.CollectFileUseCase;
import io.github.caiomc.containerlab.core.container.usecase.RecordContainerUseCase;
import io.github.caiomc.containerlab.core.container.usecase.command.ChooseContainerCommand;
import io.github.caiomc.containerlab.core.container.usecase.command.CollectFileCommand;
import io.github.caiomc.containerlab.core.container.usecase.command.UsedContainerCommand;
import io.github.caiomc.containerlab.core.container.usecase.result.ContainerChoice;
import io.github.caiomc.containerlab.core.conversation.domain.exception.ContainerUnavailableException;
import io.github.caiomc.containerlab.core.conversation.domain.model.EventType;
import io.github.caiomc.containerlab.core.conversation.domain.policy.Payloads;
import io.github.caiomc.containerlab.core.conversation.domain.policy.SandboxLinks;
import io.github.caiomc.containerlab.core.conversation.port.model.CodeModelPort;
import io.github.caiomc.containerlab.core.conversation.port.model.ModelListener;
import io.github.caiomc.containerlab.core.conversation.port.model.dto.GeneratedFile;
import io.github.caiomc.containerlab.core.conversation.port.model.dto.ModelResult;
import io.github.caiomc.containerlab.core.conversation.port.model.dto.ModelTurn;
import io.github.caiomc.containerlab.core.conversation.usecase.PublishEventUseCase;

import static java.util.Objects.isNull;
import static java.util.Objects.nonNull;

/**
 * Um turno de ponta a ponta:
 * <ol>
 *   <li>escolhe o container (reaproveitar o vivo ou abrir um novo) e mostra o cartão;</li>
 *   <li>chama o modelo com o code interpreter, repassando o código em stream e os logs;</li>
 *   <li>se a API recusar o container (outra org, expirado), anuncia o fallback e roda de novo com
 *       um container novo;</li>
 *   <li>traz os arquivos citados e troca os links {@code sandbox:} pelos de download.</li>
 * </ol>
 */
@Component
public class TurnRunner {

    private static final Logger log = LoggerFactory.getLogger(TurnRunner.class);

    /** Junta os pedaços de código até este tamanho antes de publicar (cada pedaço tem 1 a 5 caracteres). */
    static final int CODE_CHUNK = 80;

    static final String INSTRUCTIONS = """
            Você é o assistente do container-lab. Para tarefas com dados, relatórios ou arquivos, escreva e rode
            Python no code interpreter. Salve cada arquivo gerado em /mnt/data e cite-o na resposta com um link
            markdown no formato [nome](sandbox:/mnt/data/nome). Responda em português do Brasil, em poucas linhas.""";

    private final CodeModelPort model;
    private final PublishEventUseCase events;
    private final ChooseContainerUseCase choose;
    private final RecordContainerUseCase record;
    private final CollectFileUseCase collect;

    private final Clock clock;

    public TurnRunner(
            CodeModelPort model,
            PublishEventUseCase events,
            ChooseContainerUseCase choose,
            RecordContainerUseCase record,
            CollectFileUseCase collect,
            Clock clock
    ) {
        this.model = model;
        this.events = events;
        this.choose = choose;
        this.record = record;
        this.collect = collect;
        this.clock = clock;
    }

    public void run(TurnRequest request) {
        Instant start = this.clock.instant();

        try {
            ContainerChoice choice = this.choose.choose(new ChooseContainerCommand(request.conversationId(), request.pinDeployment()));

            this.publish(request, EventType.CONTAINER_OPENING, this.opening(choice));

            TurnListener listener = new TurnListener(request, choice);
            ModelResult result;

            try {
                result = this.model.run(this.modelTurn(request, choice), listener);
            } catch (ContainerUnavailableException e) {
                if (!(choice instanceof ContainerChoice.Reuse reuse)) {
                    throw e;
                }

                this.record.lost(reuse.containerId(), e.getMessage());
                this.publish(
                        request,
                        EventType.CONTAINER_FALLBACK,
                        Payloads.of(
                                "containerId", reuse.containerId(),
                                "deployment", reuse.deployment(),
                                "reason", e.getMessage()
                        )
                );

                ContainerChoice fresh = new ContainerChoice.Fresh("reuso recusado: " + e.getMessage());

                listener = new TurnListener(request, fresh);
                result = this.model.run(this.modelTurn(request, fresh), listener);
            }

            Map<String, String> links = this.collectFiles(request, result);

            this.publish(request, EventType.ASSISTANT_MESSAGE, Payloads.of("text", SandboxLinks.rewrite(result.text(), links)));
            this.publish(
                    request,
                    EventType.TURN_COMPLETED,
                    Payloads.of(
                            "seconds", this.secondsSince(start),
                            "containerId", result.containerId(),
                            "deployment", result.deployment(),
                            "reused", listener.reused,
                            "inputTokens", result.usage().inputTokens(),
                            "outputTokens", result.usage().outputTokens()
                    )
            );
        } catch (RuntimeException e) {
            log.warn("Turno {} falhou: {}", request.turnId(), e.getMessage());
            this.publish(
                    request,
                    EventType.TURN_FAILED,
                    Payloads.of(
                            "reason", e.getMessage(),
                            "seconds", this.secondsSince(start)
                    )
            );
        }
    }

    private Map<String, Object> opening(ContainerChoice choice) {
        return switch (choice) {
            case ContainerChoice.Reuse reuse -> Payloads.of(
                    "mode", "REUSE",
                    "containerId", reuse.containerId(),
                    "deployment", reuse.deployment(),
                    "pinned", nonNull(reuse.deployment()),
                    "files", reuse.files(),
                    "reason", nonNull(reuse.deployment())
                            ? "container vivo; roteamento fixo em " + reuse.deployment()
                            : "container vivo; sem roteamento fixo, o proxy escolhe a org"
            );
            case ContainerChoice.Fresh fresh -> Payloads.of(
                    "mode", "NEW",
                    "reason", fresh.reason()
            );
        };
    }

    private ModelTurn modelTurn(
            TurnRequest request,
            ContainerChoice choice
    ) {
        if (choice instanceof ContainerChoice.Reuse reuse) {
            String files = reuse.files().isEmpty()
                    ? ""
                    : "\nO container desta conversa já tem em /mnt/data: " + String.join(", ", reuse.files()) + ". Reaproveite-os.";

            return new ModelTurn(
                    INSTRUCTIONS + files,
                    request.history(),
                    request.text(),
                    reuse.containerId(),
                    reuse.deployment()
            );
        }

        return new ModelTurn(
                INSTRUCTIONS,
                request.history(),
                request.text(),
                null,
                null
        );
    }

    /**
     * @return nome do arquivo → link de download, para reescrever a resposta
     */
    private Map<String, String> collectFiles(
            TurnRequest request,
            ModelResult result
    ) {
        Map<String, String> links = new LinkedHashMap<>();
        Map<String, GeneratedFile> unique = new LinkedHashMap<>();

        result.files().forEach(file -> unique.putIfAbsent(file.fileId(), file));

        for (GeneratedFile generated : unique.values()) {
            try {
                ContainerFile file = this.collect.collect(
                        new CollectFileCommand(
                                request.conversationId(),
                                generated.containerId(),
                                result.deployment(),
                                generated.fileId(),
                                generated.filename()
                        )
                );
                String url = "/api/files/" + file.fileId();

                links.put(file.filename(), url);
                this.publish(
                        request,
                        EventType.FILE_READY,
                        Payloads.of(
                                "fileId", file.fileId(),
                                "filename", file.filename(),
                                "containerId", file.containerId(),
                                "url", url,
                                "bytes", file.size(),
                                "contentType", file.contentType(),
                                "delivery", file.delivery().name(),
                                "seconds", file.seconds()
                        )
                );
            } catch (RuntimeException e) {
                log.warn("Arquivo {} não veio do container: {}", generated.filename(), e.getMessage());
                this.publish(
                        request,
                        EventType.FILE_FAILED,
                        Payloads.of(
                                "fileId", generated.fileId(),
                                "filename", generated.filename(),
                                "reason", e.getMessage()
                        )
                );
            }
        }

        return links;
    }

    private void publish(
            TurnRequest request,
            EventType type,
            Map<String, Object> payload
    ) {
        this.events.publish(
                request.conversationId(),
                request.turnId(),
                type,
                payload
        );
    }

    private double secondsSince(Instant start) {
        return Duration.between(start, this.clock.instant()).toMillis() / 1000.0;
    }

    /**
     * Traduz o stream do modelo em eventos da conversa e registra o uso do container.
     */
    private final class TurnListener implements ModelListener {

        private final TurnRequest request;
        private final ContainerChoice choice;
        private final Map<String, Instant> started = new ConcurrentHashMap<>();
        private final Map<String, StringBuilder> pending = new ConcurrentHashMap<>();

        private volatile String containerId;
        private volatile boolean reused;

        private TurnListener(
                TurnRequest request,
                ContainerChoice choice
        ) {
            this.request = request;
            this.choice = choice;
        }

        @Override
        public synchronized void onContainer(
                String containerId,
                String deployment
        ) {
            if (nonNull(this.containerId)) {
                return;
            }

            this.containerId = containerId;
            this.reused = this.choice instanceof ContainerChoice.Reuse reuse && reuse.containerId().equals(containerId);

            ContainerSession session = TurnRunner.this.record.used(
                    new UsedContainerCommand(
                            this.request.conversationId(),
                            containerId,
                            deployment
                    )
            );

            TurnRunner.this.publish(
                    this.request,
                    EventType.CONTAINER_READY,
                    Payloads.of(
                            "containerId", containerId,
                            "deployment", deployment,
                            "reused", this.reused,
                            "status", session.status().name(),
                            "createdAt", session.createdAt().toString(),
                            "expiresAt", session.expiresAt().toString(),
                            "reuses", session.reuses()
                    )
            );
        }

        @Override
        public void onCodeStarted(String itemId) {
            this.started.put(itemId, TurnRunner.this.clock.instant());
            TurnRunner.this.publish(this.request, EventType.CODE_STARTED, Payloads.of("itemId", itemId));
        }

        @Override
        public void onCodeDelta(
                String itemId,
                String delta
        ) {
            StringBuilder buffer = this.pending.computeIfAbsent(itemId, key -> new StringBuilder());

            buffer.append(delta);

            if (buffer.length() >= CODE_CHUNK) {
                this.flush(itemId);
            }
        }

        @Override
        public void onCodeDone(
                String itemId,
                String code
        ) {
            this.flush(itemId);
            TurnRunner.this.publish(
                    this.request,
                    EventType.CODE_DONE,
                    Payloads.of(
                            "itemId", itemId,
                            "code", code
                    )
            );
        }

        @Override
        public void onCodeRunning(String itemId) {
            TurnRunner.this.publish(this.request, EventType.CODE_RUNNING, Payloads.of("itemId", itemId));
        }

        @Override
        public void onCodeCompleted(
                String itemId,
                String status,
                List<String> logs
        ) {
            Instant begin = this.started.get(itemId);

            if (nonNull(this.containerId)) {
                TurnRunner.this.record.executed(this.containerId);
            }

            TurnRunner.this.publish(
                    this.request,
                    EventType.CODE_COMPLETED,
                    Payloads.of(
                            "itemId", itemId,
                            "status", status,
                            "logs", logs,
                            "seconds", isNull(begin) ? null : TurnRunner.this.secondsSince(begin)
                    )
            );
        }

        @Override
        public void onTextDelta(String delta) {
            TurnRunner.this.publish(this.request, EventType.ASSISTANT_DELTA, Payloads.of("delta", delta));
        }

        private void flush(String itemId) {
            StringBuilder buffer = this.pending.remove(itemId);

            if (isNull(buffer) || buffer.isEmpty()) {
                return;
            }

            TurnRunner.this.publish(
                    this.request,
                    EventType.CODE_DELTA,
                    Payloads.of(
                            "itemId", itemId,
                            "delta", buffer.toString()
                    )
            );
        }
    }
}
