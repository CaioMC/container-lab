<p align="center">
  <img src="container-lab-web/public/favicon.svg" alt="Um container com um prompt de terminal" width="96">
</p>

<h1 align="center">container-lab</h1>

<p align="center">
  <b>Até onde vai o container do code interpreter da OpenAI, e quando dá para reaproveitá-lo entre turnos.</b><br>
  Um chat como o Nexo em que cada execução mostra o container que a rodou: novo ou reaproveitado, o código, os logs e os arquivos.
</p>

<p align="center">
  <img alt="Java 21" src="https://img.shields.io/badge/Java-21-orange">
  <img alt="Spring Boot" src="https://img.shields.io/badge/Spring%20Boot-3.5-6db33f">
  <img alt="React 19" src="https://img.shields.io/badge/React-19-61dafb">
  <img alt="Testes sem rede" src="https://img.shields.io/badge/testes-sem%20rede-brightgreen">
</p>

---

## 1. O que é

POC para entender, na prática, o container da OpenAI (tool `code_interpreter` da Responses API e
a API `/v1/containers`) passando pelo proxy LiteLLM da DTA: como nasce, quanto tempo vive, o que
cabe nele, o que devolve e quando dá para reaproveitá-lo para economizar.

**Os achados estão em [`docs/achados.md`](docs/achados.md).** Para quem nunca viu o assunto, comece pelo
[tutorial passo a passo](docs/tutorial-container.md) (construção, requisição, execução, retorno, exibição e ciclo de vida, com
exemplos reais da POC). Em poucas linhas:

| Ideia | O que a POC mostrou |
|---|---|
| Nascimento | Só pelo `container: {"type": "auto"}` da Responses API; `/v1/containers` dá 403 no proxy. |
| Vida | 20 min sem uso: vivo aos 18 min, `Container is expired.` aos 21. |
| Arquivos | Anotação `container_file_citation`; o download dá 403, então o arquivo vem em base64 pelos logs (caro: 35,6 mil tokens para um .docx de 37 KB). |
| Reuso | O proxy balanceia entre duas orgs e o container só existe na que o criou. Pedir `model` = deployment (`gpt-5.4-mini-openai-org-1`) com o id cru reaproveita sempre. Sem isso, cerca de metade dos reusos cai num container novo. |
| Custo | US$ 0,03 por sessão de container de 1 GB contra uns US$ 0,007 de tokens por turno: o reuso é a economia que importa. |

<p align="center">
  <img src="docs/screenshots/2-word-container-reaproveitado.png" alt="Segundo turno: cartão de container reaproveitado, código, arquivo .docx e o painel de containers" width="900">
</p>

## 2. Visão geral

```mermaid
flowchart LR
    W[container-lab-web<br/>React 19 + Vite] -- "WS /ws/conversations/{id}?lastSeq=N<br/>REST /api/..." --> S[container-lab-server<br/>Spring Boot 3.5]
    S -- "POST /responses (stream)<br/>code_interpreter" --> P[Proxy LiteLLM]
    P --> O1[OpenAI org-1]
    P --> O2[OpenAI org-2]
```

Cada execução aparece no chat assim:

1. **Cartão "container abrindo"**: id, novo ou reaproveitado, roteamento fixo ou não, o porquê e,
   se o reuso foi recusado, o fallback com o motivo.
2. **Bloco de código** com o Python que o modelo escreveu, chegando em stream.
3. **Saída**: logs, status e tempo da execução; arquivos gerados (PDF, .docx) com link para
   baixar, tamanho e como vieram.

E um **painel lateral** com o ciclo de vida dos containers da conversa: criado em, última
atividade, contagem regressiva para expirar, execuções, reusos e a economia estimada
(`reusos × US$ 0,03`).

| Primeiro turno: container novo | Sem roteamento fixo: reuso recusado e fallback |
|---|---|
| ![PDF com container novo](docs/screenshots/1-pdf-container-novo.png) | ![Fallback](docs/screenshots/4-sem-roteamento-fixo-fallback.png) |

## 3. Como rodar

**Requisitos:** Java 21, Maven 3.8+, Node 20+ e uma chave da OpenAI ou do proxy.

```bash
cp .env.example .env                      # preencha OPENAI_API_KEY e OPENAI_BASE_URL

cd container-lab-server
mvn spring-boot:run                       # API e WebSocket em 127.0.0.1:8081

cd ../container-lab-web                   # em outro terminal
npm install
npm run dev                               # abra http://localhost:5174
```

No chat: "gere um PDF com um relatório de vendas fictício" e depois "agora um Word com o mesmo
conteúdo". O segundo cartão diz **Container reaproveitado**. Desmarque **Roteamento fixo** no
composer para ver o fallback (acontece em cerca de metade das tentativas).

| Variável | Padrão | Para que serve |
|---|---|---|
| `OPENAI_API_KEY` | — | Chave da OpenAI ou do proxy. Sem ela o servidor sobe e os turnos falham pedindo a chave. |
| `OPENAI_BASE_URL` | `https://api.openai.com/v1` | API compatível com a OpenAI (o proxy LiteLLM). |
| `OPENAI_MODEL` | `gpt-5.4-mini` | Modelo do primeiro turno; no reuso com roteamento fixo vale o deployment do container. |
| `LAB_PIN_DEPLOYMENT` | `true` | Padrão do roteamento fixo (o composer muda por mensagem). |
| `LAB_WEB_ORIGIN` | `http://localhost:5174` | Única origem aceita no WebSocket. |

A sonda que gerou os números de [`docs/achados.md`](docs/achados.md) roda sozinha, só com a
biblioteca padrão do Python:

```bash
python3 scripts/probe_proxy.py roteamento 4   # compara as formas de reusar o container (cerca de 1 min)
python3 scripts/probe_proxy.py expiracao 21   # testa o container aos 18 e aos 21 min ociosos
python3 scripts/probe_proxy.py arquivos       # download pelo proxy, base64 e eventos do streaming
python3 scripts/probe_proxy.py limites        # memory_limit, CPU, disco, rede, custo do base64
```

## 4. Organização do código

```
container-lab/
├── 🖥️ container-lab-server/   Java 21 + Spring Boot 3.5, Clean Architecture por domínio
├── 🌐 container-lab-web/      React 19 + Vite: chat, cartões e painel de containers
├── 🔬 scripts/probe_proxy.py  sonda do proxy (sem dependências)
└── 📚 docs/                   tutorial, achados, sequências, saídas da sonda e screenshots
```

O servidor reaproveita do Nexo o cliente HTTP da OpenAI, o protocolo do WebSocket (eventos
numerados com replay por `lastSeq`) e o desenho do hub de eventos. Não tem banco: conversas,
eventos, containers e arquivos ficam na memória (um container morre em 20 min de qualquer jeito).

### 📦 Domínio `container`

| Camada | Classes | O que é |
|---|---|---|
| `domain/model` | `ContainerSession`, `ContainerStatus`, `ContainerFile`, `FileDelivery` | O container na conversa: criado, última atividade, expira em, execuções, reusos |
| `port` | `ContainerSessionRepository`, `ContainerFileRepository`, `ContainerFilePort`, `ContainerEventsPort` | Guardar, trazer arquivos, anunciar mudanças |
| `usecase` | `ChooseContainerUseCase`, `RecordContainerUseCase`, `CollectFileUseCase`, `ListContainersUseCase`, `GetContainerFileUseCase`, `ExpireContainersUseCase` | Reaproveitar ou abrir; registrar uso; trazer arquivo; painel |
| `application` | `ContainerLifecycleService`, `ContainerFileService`, `ContainerQueryService`, `ContainerSettings` | Regras de reuso, expiração e contagem |
| `adapters` | `OpenAiContainerFileAdapter`, `InMemoryContainerSessionRepository`, `InMemoryContainerFileRepository`, `ContainerJanitor`, `ConversationContainerEventsAdapter`, `ContainerController` | Download ou base64, memória, varredura de expirados, `container.updated`, REST |

### 💬 Domínio `conversation`

| Camada | Classes | O que é |
|---|---|---|
| `domain/model` | `Conversation`, `ConversationEvent`, `EventType`, `ChatMessage` | Conversa e os eventos numerados |
| `domain/policy` | `SandboxLinks`, `Payloads` | Troca `sandbox:/mnt/data/x` pelo link de download |
| `port` | `CodeModelPort`, `ModelListener`, `EventStorePort`, `ConversationRepository` | O modelo com code interpreter, em stream |
| `application` | `SendMessageService`, `TurnRunner`, `ConversationEventHubService`, `ConversationService` | O turno: escolhe container, chama o modelo, fallback, arquivos |
| `adapters` | `OpenAiCodeInterpreterAdapter`, `ResponsesRequestMapper`, `CodeInterpreterStreamReader`, `ResponsesResultParser`, `ConversationWebSocketHandler`, `InMemoryEventStore` | Responses API, SSE → eventos, WebSocket |
| `adapters/shared/openai` | `OpenAiHttpClient`, `OpenAiSettings`, `ProxyIds` | Cliente HTTP (do Nexo) e a abertura dos ids do LiteLLM |

O caminho de um turno:

```
user.message → SendMessageService → TurnRunner
  → ContainerLifecycleService.choose (Reuse | Fresh) → container.opening
  → OpenAiCodeInterpreterAdapter.run (SSE) → container.ready, code.*, assistant.delta
      ↳ 404/400 de container → container.fallback → roda de novo com container novo
  → ContainerFileService.collect (download | base64) → file.ready
  → assistant.message (links trocados) → turn.completed
```

| Quer entender... | Abra |
|---|---|
| A decisão de reaproveitar e a expiração | `core/container/application/ContainerLifecycleService.java` |
| O turno com fallback | `core/conversation/application/TurnRunner.java` |
| O pedido à Responses API (roteamento fixo) | `adapters/conversation/openai/mapper/ResponsesRequestMapper.java` |
| Os ids de 189 caracteres do LiteLLM | `adapters/shared/openai/ProxyIds.java` |
| O base64 pelos logs | `adapters/container/openai/OpenAiContainerFileAdapter.java` |
| O tutorial passo a passo | [`docs/tutorial-container.md`](docs/tutorial-container.md) |
| Os fluxos classe a classe | [`docs/sequencias.md`](docs/sequencias.md) |

## 5. Testes

```bash
cd container-lab-server && mvn verify     # 39 testes sem rede; o teste ao vivo é pulado
LAB_LIVE=1 mvn verify                     # + LiveContainerIT com o proxy de verdade (cerca de 30 s)
cd ../container-lab-web && npm test       # 7 testes (vitest)
```

- **Core sem framework nem mock**: dublês escritos à mão (`ContainerTestDoubles`,
  `ConversationTestDoubles`), relógio que o teste avança (`MutableClock`) para expirar
  containers sem esperar 20 min.
- **Adapters contra um servidor HTTP local** (`FakeOpenAi`, do JDK) servindo **um stream SSE
  real capturado do proxy** (`src/test/resources/openai/stream-pdf.sse`) e os erros reais de
  container de outra org (404) e expirado (400).
- **`LiveContainerIT`** roda o roteiro da POC pelo WebSocket com o proxy e confere que o segundo
  turno reaproveita o container do primeiro e que o PDF e o .docx chegam.

## 6. Marcos

| | Marco | O que entrega |
|:-:|---|---|
| ✅ | **Sonda** | `scripts/probe_proxy.py`: geração, `/containers`, roteamento, expiração, arquivos, limites |
| ✅ | **Servidor** | Turnos com code interpreter em stream, reuso com roteamento fixo e fallback, arquivos por download ou base64, painel |
| ✅ | **Web** | Cartão de container, código em stream, saída com logs e arquivos, painel com contagem regressiva |
| ⏳ | **Depois** | Achar arquivos não citados pelos caminhos `/mnt/data` do código; upload de arquivos (depende do gateway liberar `/v1/files`) |
