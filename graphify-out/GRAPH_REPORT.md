# Graph Report - poc-container-lab  (2026-12-16)

## Corpus Check
- 141 files · ~23,977 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 6 file(s) not represented in the graph (top: (none) 4, .example 1, .css 1)

## Summary
- 944 nodes · 2485 edges · 37 communities (26 shown, 11 thin omitted)
- Extraction: 91% EXTRACTED · 9% INFERRED · 0% AMBIGUOUS · INFERRED: 212 edges (avg confidence: 0.86)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `e7ac0ef0`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- ContainerSession
- com.fasterxml.jackson.databind.ObjectMapper
- ContainerControllerTest.java
- ModelListener
- TurnRunnerTest.java
- TurnRunner.java
- .run
- Conversation
- .run
- package.json
- container
- probe_proxy.py
- with
- OpenAiSettings
- ConversationWebSocketHandler.java
- App.tsx
- OpenAiHttpClient
- ConversationSocket
- ChatView.tsx
- ContainerPanel.tsx
- compilerOptions
- Fluxos do código: diagramas de sequência
- OpenAiCodeInterpreterAdapterTest.java
- WebSocketConfig
- OpenAiContainerFileAdapterTest
- ConversationWebSocketHandler
- conversationReducer.ts
- LiveContainerIT
- Recorder
- EventMessageMapper
- ContainerLabApplication.java
- ExpireContainersUseCase
- .handleTextMessage
- CLAUDE.md
- io.github.caiomc:container-lab-server

## God Nodes (most connected - your core abstractions)
1. `ContainerSession` - 52 edges
2. `EventType` - 39 edges
3. `ContainerFile` - 29 edges
4. `ConversationEvent` - 25 edges
5. `Conversation` - 25 edges
6. `ModelListener` - 24 edges
7. `ContainerLifecycleService` - 23 edges
8. `OpenAiHttpClient` - 22 edges
9. `TurnRunner` - 20 edges
10. `OpenAiSettings` - 19 edges

## Surprising Connections (you probably didn't know these)
- `5. Testes` --references--> `LiveContainerIT`  [INFERRED]
  README.md → container-lab-server/src/test/java/io/github/caiomc/containerlab/it/LiveContainerIT.java
- `📦 Domínio `container`` --references--> `InMemoryContainerSessionRepository`  [INFERRED]
  README.md → container-lab-server/src/main/java/io/github/caiomc/containerlab/adapters/container/persistence/InMemoryContainerSessionRepository.java
- `📦 Domínio `container`` --references--> `ContainerSettings`  [INFERRED]
  README.md → container-lab-server/src/main/java/io/github/caiomc/containerlab/core/container/application/ContainerSettings.java
- `📦 Domínio `container`` --references--> `ContainerSession`  [INFERRED]
  README.md → container-lab-server/src/main/java/io/github/caiomc/containerlab/core/container/domain/model/ContainerSession.java
- `📦 Domínio `container`` --references--> `ContainerEventsPort`  [INFERRED]
  README.md → container-lab-server/src/main/java/io/github/caiomc/containerlab/core/container/port/event/ContainerEventsPort.java

## Import Cycles
- None detected.

## Communities (37 total, 11 thin omitted)

### Community 0 - "ContainerSession"
Cohesion: 0.08
Nodes (14): InMemoryContainerSessionRepository, ContainerLifecycleService, ContainerQueryService, ContainerSettings, ContainerSession, ContainerEventsPort, ContainerSessionRepository, ChooseContainerCommand (+6 more)

### Community 1 - "com.fasterxml.jackson.databind.ObjectMapper"
Cohesion: 0.17
Nodes (5): OpenAiContainerFileAdapter, CodeInterpreterStreamReader, ResponsesRequestMapper, ResponsesResultParser, OpenAiCodeInterpreterAdapter

### Community 2 - "ContainerControllerTest.java"
Cohesion: 0.06
Nodes (12): ContainerController, ContainerExceptionHandler, ContainerWebMapper, ContainerPanelResponse, ContainerResponse, ConversationExceptionHandler, ContainerFileNotFoundException, GetContainerFileUseCase (+4 more)

### Community 3 - "ModelListener"
Cohesion: 0.08
Nodes (15): Decoded, ProxyIds, CodeModelPort, GeneratedFile, ModelResult, ModelTurn, ModelUsage, ModelListener (+7 more)

### Community 4 - "TurnRunnerTest.java"
Cohesion: 0.05
Nodes (21): InMemoryContainerFileRepository, ContainerFileService, FileUnavailableException, ContainerFile, ContainerStatus, ACTIVE, EXPIRED, LOST (+13 more)

### Community 5 - "TurnRunner.java"
Cohesion: 0.05
Nodes (29): ConversationContainerEventsAdapter, InMemoryEventStore, EventMessage, ConversationEventHubService, ConversationEvent, EventType, ASSISTANT_DELTA, ASSISTANT_MESSAGE (+21 more)

### Community 6 - ".run"
Cohesion: 0.28
Nodes (3): OpenAiCodeInterpreterAdapterTest, FakeOpenAi, Reply

### Community 7 - "Conversation"
Cohesion: 0.09
Nodes (13): InMemoryConversationRepository, ConversationController, ConversationWebMapper, ConversationResponse, ConversationService, ConversationSettings, SendMessageService, Conversation (+5 more)

### Community 8 - ".run"
Cohesion: 0.15
Nodes (7): ChooseContainerUseCase, ContainerChoice, Fresh, TurnRequest, TurnListener, TurnRunner, RecordingRunner

### Community 9 - "package.json"
Cohesion: 0.07
Nodes (34): dependencies, react@^19.2.0, react-dom@^19.2.0, description, devDependencies, jsdom@^27.0.0, @testing-library/jest-dom@^6.6.0, @testing-library/react@^16.3.0 (+26 more)

### Community 10 - "container"
Cohesion: 0.07
Nodes (29): name, import, deployment-suffix, idle-timeout, janitor-interval, pin-deployment, session-price-usd, history-turns (+21 more)

### Community 12 - "probe_proxy.py"
Cohesion: 0.20
Nodes (13): arquivos(), arquivos_de(), basico(), chamadas(), decodificar(), expiracao(), ferramenta(), http() (+5 more)

### Community 13 - "with"
Cohesion: 0.09
Nodes (24): run, jobs, server, web, name, on, pull_request, push (+16 more)

### Community 14 - "OpenAiSettings"
Cohesion: 0.19
Nodes (4): ContainerConfig, ConversationConfig, SharedConfig, OpenAiSettings

### Community 15 - "ConversationWebSocketHandler.java"
Cohesion: 0.15
Nodes (4): TurnInProgressException, WatchConversationCommand, ConversationWatch, WatchConversationUseCase

### Community 16 - "App.tsx"
Cohesion: 0.19
Nodes (12): CommandRejected, ConversationSocketOptions, FINAL_CLOSE, api, Action, AckMessage, Command, CommandType (+4 more)

### Community 17 - "OpenAiHttpClient"
Cohesion: 0.24
Nodes (4): OpenAiApiException, OpenAiNotConfiguredException, BinaryResponse, OpenAiHttpClient

### Community 18 - "ConversationSocket"
Cohesion: 0.15
Nodes (5): ConversationSocket, App(), reducer(), NackMessage, ServerMessage

### Community 19 - "ChatView.tsx"
Cohesion: 0.17
Nodes (15): ConnectionState, ChatView(), ChatViewProps, Item(), CodeBlock(), Composer(), ComposerProps, DELIVERY (+7 more)

### Community 20 - "ContainerPanel.tsx"
Cohesion: 0.21
Nodes (10): ContainerCard(), ContainerPanel(), ContainerPanelProps, STATUS, NOW, ContainerCardItem, ContainerInfo, clock() (+2 more)

### Community 21 - "compilerOptions"
Cohesion: 0.12
Nodes (16): compilerOptions, isolatedModules, jsx, lib, module, moduleResolution, noEmit, noFallthroughCasesInSwitch (+8 more)

### Community 22 - "Fluxos do código: diagramas de sequência"
Cohesion: 0.07
Nodes (27): 1. Como o container nasce, 2. Tempo de vida, 3. O que cabe no container, 4.1 Eventos do streaming, 4.2 Arquivos, 4.3 Os ids do LiteLLM, 4. O que devolve, 5. Reuso entre turnos (+19 more)

### Community 23 - "OpenAiCodeInterpreterAdapterTest.java"
Cohesion: 0.18
Nodes (5): ContainerUnavailableException, ChatMessage, Role, ASSISTANT, USER

### Community 24 - "WebSocketConfig"
Cohesion: 0.19
Nodes (4): ContainerProperties, ConversationProperties, WebSocketConfig, OpenAiProperties

### Community 27 - "conversationReducer.ts"
Cohesion: 0.24
Nodes (13): STATUS, addFile(), appendAssistant(), CodeItem, finishAssistant(), initialState, push(), reduce() (+5 more)

### Community 30 - "EventMessageMapper"
Cohesion: 0.15
Nodes (5): EventMessageMapper, AckMessage, ClientCommandMessage, NackMessage, SendMessageUseCase

## Knowledge Gaps
- **25 isolated node(s):** `ACTIVE`, `EXPIRED`, `LOST`, `ASSISTANT_DELTA`, `ASSISTANT_MESSAGE` (+20 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 214 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **11 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `ContainerSession` connect `ContainerSession` to `ExpireContainersUseCase`, `ContainerControllerTest.java`, `TurnRunnerTest.java`, `TurnRunner.java`?**
  _High betweenness centrality (0.048) - this node is a cross-community bridge._
- **What connects `ACTIVE`, `EXPIRED`, `LOST` to the rest of the system?**
  _25 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `ContainerSession` be split into smaller, more focused modules?**
  _Cohesion score 0.0824016563146998 - nodes in this community are weakly interconnected._
- **Why does `EventType` connect `TurnRunner.java` to `.run`, `ModelListener`, `TurnRunnerTest.java`?**
  _High betweenness centrality (0.040) - this node is a cross-community bridge._
- **Should `ContainerControllerTest.java` be split into smaller, more focused modules?**
  _Cohesion score 0.05704365079365079 - nodes in this community are weakly interconnected._
- **Why does `ModelListener` connect `ModelListener` to `com.fasterxml.jackson.databind.ObjectMapper`, `TurnRunner.java`, `.run`, `.run`, `OpenAiCodeInterpreterAdapterTest.java`, `Recorder`?**
  _High betweenness centrality (0.029) - this node is a cross-community bridge._
- **Should `ModelListener` be split into smaller, more focused modules?**
  _Cohesion score 0.08045977011494253 - nodes in this community are weakly interconnected._