# Fluxos do código: diagramas de sequência

Cada diagrama segue uma requisição (ou um gatilho interno) pelas classes reais do
`container-lab-server`, na ordem em que o código executa. Os participantes são as classes; as
mensagens são os métodos chamados.

| # | Fluxo | Gatilho |
|---|---|---|
| 0 | [Mapa das camadas](#0-mapa-das-camadas) | — |
| 1 | [Primeiro turno: container novo](#1-primeiro-turno-container-novo) | `user.message` no WebSocket |
| 2 | [Segundo turno: reuso com roteamento fixo](#2-segundo-turno-reuso-com-roteamento-fixo) | `user.message` |
| 3 | [Reuso recusado: fallback](#3-reuso-recusado-fallback) | `user.message` sem roteamento fixo |
| 4 | [Trazer o arquivo do container](#4-trazer-o-arquivo-do-container) | anotação `container_file_citation` |
| 5 | [Expiração e painel](#5-expiração-e-painel) | `@Scheduled` a cada 30 s |
| 6 | [Reconectar sem perder eventos](#6-reconectar-sem-perder-eventos) | `WS /ws/conversations/{id}?lastSeq=N` |

## 0. Mapa das camadas

As setas apontam no sentido da dependência: tudo aponta para o **core**, e o core não conhece
Spring MVC, WebSocket nem HTTP. O domínio de conversa usa o de container pelos casos de uso.

```mermaid
flowchart LR
    subgraph entrada["adapters (entrada)"]
        WS[ConversationWebSocketHandler]
        CC[ConversationController]
        KC[ContainerController]
        JN[ContainerJanitor]
    end

    subgraph core["core"]
        subgraph conversation["conversation"]
            SMS[SendMessageService]
            TR[TurnRunner]
            HUB[ConversationEventHubService]
        end
        subgraph container["container"]
            CLS[ContainerLifecycleService]
            CFS[ContainerFileService]
            CQS[ContainerQueryService]
        end
    end

    subgraph saida["adapters (saída)"]
        CIA[OpenAiCodeInterpreterAdapter]
        CFA[OpenAiContainerFileAdapter]
        CEA[ConversationContainerEventsAdapter]
        MEM[InMemory* repositórios]
        HTTP[OpenAiHttpClient]
    end

    WS --> SMS
    WS --> HUB
    CC --> SMS
    KC --> CQS
    KC --> CFS
    JN --> CLS
    SMS --> TR
    TR --> CLS
    TR --> CFS
    TR --> HUB
    TR -. CodeModelPort .-> CIA
    CFS -. ContainerFilePort .-> CFA
    CLS -. ContainerEventsPort .-> CEA
    CEA --> HUB
    CIA --> HTTP
    CFA --> HTTP
    HUB -. EventStorePort .-> MEM
    CLS -. ContainerSessionRepository .-> MEM
```

## 1. Primeiro turno: container novo

```mermaid
sequenceDiagram
    actor U as Navegador
    participant WS as ConversationWebSocketHandler
    participant SMS as SendMessageService
    participant TR as TurnRunner
    participant CLS as ContainerLifecycleService
    participant CIA as OpenAiCodeInterpreterAdapter
    participant RD as CodeInterpreterStreamReader
    participant HUB as ConversationEventHubService

    U->>WS: {"type":"user.message","payload":{"text":"gere um PDF...","pinDeployment":true}}
    WS->>SMS: send(SendMessageCommand)
    SMS->>HUB: publish(message.user), publish(turn.started)
    SMS-->>WS: turnId (ack)
    SMS->>TR: run(TurnRequest) numa thread virtual
    TR->>CLS: choose(ChooseContainerCommand)
    CLS-->>TR: ContainerChoice.Fresh("primeira execução da conversa")
    TR->>HUB: publish(container.opening {mode: NEW})
    TR->>CIA: run(ModelTurn sem containerId, TurnListener)
    Note over CIA: POST /responses stream=true<br/>container: {"type":"auto"}
    CIA->>RD: accept(response.output_item.added)
    RD->>TR: onContainer(cntr_cru, gpt-5.4-mini-openai-org-2)
    Note over RD: ProxyIds.decode abre o id de 189 caracteres
    TR->>CLS: used(UsedContainerCommand)
    CLS->>HUB: container.updated (via ContainerEventsPort)
    TR->>HUB: publish(container.ready {reused: false})
    RD->>TR: onCodeDelta... (agrupados em 80 caracteres)
    TR->>HUB: publish(code.delta)
    RD->>TR: onCodeRunning, onCodeCompleted(logs)
    TR->>CLS: executed(containerId)
    TR->>HUB: publish(code.running), publish(code.completed {logs, seconds})
    CIA-->>TR: ModelResult(texto, arquivos, usage)
    Note over TR: fluxo 4: trazer cada arquivo citado
    TR->>HUB: publish(assistant.message com /api/files/...)
    TR->>HUB: publish(turn.completed {reused: false, tokens})
    HUB-->>U: cada evento com seq, ao vivo
```

## 2. Segundo turno: reuso com roteamento fixo

```mermaid
sequenceDiagram
    participant TR as TurnRunner
    participant CLS as ContainerLifecycleService
    participant CIA as OpenAiCodeInterpreterAdapter
    participant RM as ResponsesRequestMapper
    participant HUB as ConversationEventHubService

    TR->>CLS: choose(conversa, pin=true)
    Note over CLS: há container ACTIVE com expiresAt no futuro
    CLS-->>TR: Reuse(cntr_cru, deployment org-2, ["relatorio.pdf"])
    TR->>HUB: publish(container.opening {mode: REUSE, pinned: true, files})
    TR->>CIA: run(ModelTurn(containerId, deployment))
    CIA->>RM: toRequest
    Note over RM: model = gpt-5.4-mini-openai-org-2<br/>tools[0].container = "cntr_..." (cru, ≤ 64)
    CIA-->>TR: onContainer(mesmo cntr_cru)
    TR->>CLS: used(...)
    Note over CLS: usableAt(now) → reused(now): reuses + 1, expiresAt = now + 20 min
    TR->>HUB: publish(container.ready {reused: true, reuses: 1})
```

## 3. Reuso recusado: fallback

Sem roteamento fixo o proxy escolhe a org; se escolher a outra, o container não existe lá.

```mermaid
sequenceDiagram
    participant TR as TurnRunner
    participant CLS as ContainerLifecycleService
    participant CIA as OpenAiCodeInterpreterAdapter
    participant HUB as ConversationEventHubService

    TR->>CLS: choose(conversa, pin=false)
    CLS-->>TR: Reuse(cntr_a, deployment=null)
    TR->>HUB: publish(container.opening {mode: REUSE, pinned: false})
    TR->>CIA: run(ModelTurn(cntr_a, model padrão))
    Note over CIA: proxy manda para a org-2<br/>HTTP 404 "Container with id 'cntr_a' not found."<br/>(ou 400 "Container is expired.")
    CIA-->>TR: ContainerUnavailableException
    TR->>CLS: lost(cntr_a, motivo)
    TR->>HUB: publish(container.fallback {containerId, reason})
    TR->>CIA: run(ModelTurn sem containerId)
    CIA-->>TR: onContainer(cntr_b, org-2)
    TR->>HUB: publish(container.ready {reused: false})
```

## 4. Trazer o arquivo do container

```mermaid
sequenceDiagram
    participant TR as TurnRunner
    participant CFS as ContainerFileService
    participant CFA as OpenAiContainerFileAdapter
    participant HTTP as OpenAiHttpClient
    participant CLS as ContainerLifecycleService
    participant HUB as ConversationEventHubService

    TR->>CFS: collect(CollectFileCommand(containerId, deployment, fileId, filename))
    CFS->>CFA: fetch(...)
    CFA->>HTTP: download("/containers/{id}/files/{file}/content")
    alt proxy deixa (OpenAI direta)
        HTTP-->>CFA: 200 bytes
        CFA-->>CFS: FetchedFile(DOWNLOAD)
    else proxy da DTA
        HTTP-->>CFA: 403 text/html
        CFA->>HTTP: post("/responses", código que imprime base64 entre B64BEGIN/B64END)
        Note over CFA: mesmo container, model = deployment dele, tool_choice required<br/>até 2 tentativas
        HTTP-->>CFA: logs com o base64
        CFA-->>CFS: FetchedFile(BASE64)
        CFS->>CLS: executed(containerId)
    end
    CFS-->>TR: ContainerFile (guardado em InMemoryContainerFileRepository)
    TR->>HUB: publish(file.ready {url: /api/files/{fileId}, delivery, bytes, seconds})
    Note over TR: SandboxLinks.rewrite troca sandbox:/mnt/data/nome pelo link de download
```

## 5. Expiração e painel

```mermaid
sequenceDiagram
    participant JN as ContainerJanitor
    participant CLS as ContainerLifecycleService
    participant CEA as ConversationContainerEventsAdapter
    participant HUB as ConversationEventHubService
    actor U as Painel lateral

    loop a cada lab.container.janitor-interval (30 s)
        JN->>CLS: expire()
        Note over CLS: ACTIVE e now ≥ expiresAt → expired()
        CLS->>CEA: changed(session)
        CEA->>HUB: publish(container.updated {status: EXPIRED})
        HUB-->>U: atualiza a linha do container
    end
```

## 6. Reconectar sem perder eventos

```mermaid
sequenceDiagram
    actor U as ConversationSocket (web)
    participant WS as ConversationWebSocketHandler
    participant HUB as ConversationEventHubService
    participant ST as InMemoryEventStore

    U->>WS: conecta com ?lastSeq=42
    WS->>HUB: watch(WatchConversationCommand(id, 42), listener)
    Note over HUB: sob o lock da conversa
    HUB->>ST: findAfter(id, 42)
    ST-->>HUB: eventos 43..N
    HUB-->>U: replay
    HUB->>HUB: registra o listener (ao vivo a partir de N+1)
```
