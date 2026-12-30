# Tutorial: como funciona o container do code interpreter da OpenAI

Este tutorial é para quem nunca viu o assunto. Ele segue um turno de conversa do começo ao fim
("gere um PDF com um relatório de vendas") e mostra, em cada etapa, o que a OpenAI faz, o JSON
que trafega e o código do `container-lab-server` e do `container-lab-web` que cuida daquele
pedaço. Todos os exemplos vêm da POC. Ids e textos longos aparecem abreviados com `…`, e as orgs
do proxy aparecem como `org-N`.

**Fontes oficiais:**
[guia do Code Interpreter](https://developers.openai.com/api/docs/guides/tools-code-interpreter) e
[referência da API de containers](https://developers.openai.com/api/reference/python/resources/containers).
Os números medidos no proxy estão em [`achados.md`](achados.md), e os dados brutos em
[`sonda/`](sonda/). Os fluxos entre as classes estão em [`sequencias.md`](sequencias.md).

## Índice

0. [A ideia em um minuto](#0-a-ideia-em-um-minuto)
1. [Construção do container](#1-construção-do-container)
2. [Como dizemos à OpenAI qual container usar](#2-como-dizemos-à-openai-qual-container-usar)
3. [Execução: o que acontece lá dentro](#3-execução-o-que-acontece-lá-dentro)
4. [O que volta: código, logs e arquivos](#4-o-que-volta-código-logs-e-arquivos)
5. [Como exibimos no container-lab-web](#5-como-exibimos-no-container-lab-web)
6. [Ciclo de vida e reuso](#6-ciclo-de-vida-e-reuso)
7. [Para ir além](#7-para-ir-além)

---

## 0. A ideia em um minuto

Um modelo de linguagem não executa nada: ele só produz texto. A tool **`code_interpreter`** da
Responses API dá a ele um computador. O modelo escreve Python, a OpenAI roda esse Python num
**container** (uma máquina isolada e descartável, com Python, bibliotecas e uma pasta de
trabalho `/mnt/data`) e devolve ao modelo a saída. O modelo olha o resultado, escreve mais
código se precisar e por fim responde. Arquivos que o código grava em `/mnt/data` (PDF, .docx,
planilha) ficam no container e a resposta os cita.

```mermaid
sequenceDiagram
    actor U as Usuário
    participant S as container-lab-server
    participant API as Responses API (via proxy)
    participant M as Modelo
    participant C as Container

    U->>S: "gere um PDF com um relatório de vendas"
    S->>API: POST /responses (tools: code_interpreter)
    API->>C: cria o container (modo auto)
    API->>M: prompt + ferramenta
    M-->>API: código Python
    API-->>S: stream: response.code_interpreter_call_code.delta
    API->>C: roda o código
    C-->>API: logs e arquivo em /mnt/data/vendas.pdf
    API->>M: logs
    M-->>API: texto com [vendas.pdf](sandbox:/mnt/data/vendas.pdf)
    API-->>S: stream: logs, texto e anotação container_file_citation
    S->>C: traz o arquivo (download ou base64 pelos logs)
    S-->>U: código, saída, link do arquivo
```

Três fatos explicam quase todo o resto:

1. O container **vive 20 minutos** sem uso e depois é apagado com tudo que tinha dentro.
2. Ele **não tem rede**. Só roda o que já está instalado.
3. Quem cobra é a **sessão de container** (US$ 0,03 para 1 GB), além dos tokens. Reaproveitar o
   container entre turnos é a economia que importa.

---

## 1. Construção do container

### 1.1 O que é

Um sandbox Linux que a OpenAI hospeda. O modelo não conversa com ele diretamente: a OpenAI
recebe o código do modelo, executa no container e devolve a saída. Cada container tem um id
`cntr_...` e uma pasta `/mnt/data` onde ficam os arquivos.

### 1.2 Quem cria: dois modos

| Modo | Como | Quando usar |
|---|---|---|
| **Automático** | Na Responses API: `"container": {"type": "auto"}` | O padrão. A OpenAI cria um container novo, ou reaproveita um ativo usado por um `code_interpreter_call` que ainda esteja no contexto do modelo. |
| **Explícito** | `POST /v1/containers` e depois `"container": "cntr_..."` na Responses API | Quando você precisa configurar antes: `name`, `memory_limit`, `expires_after`, `network_policy`, subir arquivos. |

Modo automático, o que a POC usa:

```json
{
  "model": "gpt-5.4-mini",
  "tools": [
    { "type": "code_interpreter", "container": { "type": "auto" } }
  ],
  "input": "gere um PDF com um relatório de vendas fictício"
}
```

Modo explícito, direto na OpenAI (campos da
[API de containers](https://developers.openai.com/api/reference/python/resources/containers)):

```http
POST /v1/containers
{ "name": "analise", "memory_limit": "4g", "expires_after": { "anchor": "last_active_at", "minutes": 20 } }
```

```json
{
  "tools": [
    { "type": "code_interpreter", "container": "cntr_6b2274…" }
  ]
}
```

**No proxy da POC só existe o modo automático.** Toda a rota `/v1/containers` responde
`HTTP 403` com uma página HTML, vinda do gateway na frente do LiteLLM
([`sonda/relatorio_containers_api.json`](sonda/relatorio_containers_api.json)):

| Rota | Resposta no proxy |
|---|---|
| `POST /v1/containers` | 403 `text/html` |
| `GET /v1/containers`, `GET /v1/containers/{id}` | 403 `text/html` |
| `GET /v1/containers/{id}/files` | 403 `text/html` |
| `GET /v1/containers/{id}/files/{file}/content` | 403 `text/html` |

Na prática: pelo proxy não dá para criar o container antes do turno, escolher `expires_after`,
pedir rede, subir arquivo do usuário nem listar o que há dentro. O container nasce junto com o
primeiro `code_interpreter_call`, e o primeiro turno de um PDF leva cerca de 9 a 11 s no total.

### 1.3 O que vem dentro

Medido rodando código dentro do container
([`sonda/relatorio_limites.json`](sonda/relatorio_limites.json)):

| | Padrão (`1g`) | `memory_limit: "4g"` |
|---|---:|---:|
| Memória que o sistema enxerga | 2,9 GB | 5,8 GB |
| CPUs | 2 | 2 |
| Disco em `/mnt/data` | 31,4 GB | 31,4 GB |
| Rede de saída | não (falha de DNS) | não |

- **Memória:** `memory_limit` aceita `1g` (padrão), `4g`, `16g` e `64g` e vale para a vida toda
  do container. Os números acima são os da máquina virtual; o limite cobrado é o do tier.
  `4g` passou pelo proxy no modo automático:

  ```json
  { "type": "code_interpreter", "container": { "type": "auto", "memory_limit": "4g" } }
  ```

- **Rede:** nenhuma. `socket.gaierror` ao resolver qualquer nome. Na API de containers existe
  `network_policy` (`disabled` ou `allowlist`), mas ela só é alcançável no modo explícito.
- **Bibliotecas:** o modelo usou, sem instalar nada, `reportlab`, `python-docx`, `PyPDF2` e
  `fitz` (PyMuPDF). Como não há rede, `pip install` não funciona: o que o modelo pode usar é o
  que já está na imagem.
- **Formatos:** o guia lista `.pdf`, `.docx`, `.xlsx`, `.pptx`, `.csv`, `.png`, `.zip`, entre
  outros.
- **Não documentado:** tamanho máximo de upload, CPU por tier e tempo máximo de uma execução.

### 1.4 O que o proxy permite

| Recurso | Pelo proxy |
|---|---|
| Responses API com `code_interpreter` e `container: {"type": "auto"}` | ✅ |
| `memory_limit` no container automático | ✅ (`4g` testado) |
| Streaming dos eventos `code_interpreter_call.*` | ✅ |
| `include: ["code_interpreter_call.outputs"]` (logs) | ✅ |
| Anotações `container_file_citation` | ✅ |
| Reusar container pelo id cru | ⚠️ só na org que o criou; com `model` = deployment, ✅ |
| `previous_response_id` | ⚠️ só na mesma org |
| `/v1/containers` (criar, listar, consultar, arquivos, download) | ❌ 403 |
| `/v1/files` | ❌ 403 |

---

## 2. Como dizemos à OpenAI qual container usar

O servidor monta a requisição em
[`ResponsesRequestMapper`](../container-lab-server/src/main/java/io/github/caiomc/containerlab/adapters/conversation/openai/mapper/ResponsesRequestMapper.java).
O histórico vai inteiro em `input`, sem `previous_response_id`, porque `previous_response_id`
também só funciona na org que gerou a resposta.

### 2.1 Primeiro turno: `container: {type: auto}`

```json
{
  "model": "gpt-5.4-mini",
  "stream": true,
  "instructions": "Você é o assistente do container-lab. Para tarefas com dados, relatórios ou arquivos, escreva e rode Python no code interpreter. Salve cada arquivo gerado em /mnt/data e cite-o na resposta com um link markdown no formato [nome](sandbox:/mnt/data/nome). Responda em português do Brasil, em poucas linhas.",
  "include": ["code_interpreter_call.outputs"],
  "input": [
    { "role": "user", "content": "gere um PDF com um relatório de vendas fictício" }
  ],
  "tools": [
    { "type": "code_interpreter", "container": { "type": "auto" } }
  ]
}
```

Três campos merecem atenção:

- `tools[0].container` é `{"type": "auto"}`: a OpenAI abre um container.
- `include: ["code_interpreter_call.outputs"]` pede os **logs** da execução. Sem ele o item
  `code_interpreter_call` volta sem os logs.
- As `instructions` mandam salvar em `/mnt/data` e citar o arquivo como
  `[nome](sandbox:/mnt/data/nome)`. A anotação `container_file_citation` só existe quando o
  modelo cita o arquivo no texto (seção 4.3).

O trecho do mapper que decide entre os dois formatos:

```java
ObjectNode tool = body.putArray("tools").addObject().put("type", "code_interpreter");

if (nonNull(turn.containerId())) {
    tool.put("container", turn.containerId());         // reuso: id cru, string
} else {
    tool.putObject("container").put("type", "auto");   // primeiro turno: container novo
}
```

### 2.2 Turnos seguintes: id cru e `model` fixo no deployment

```json
{
  "model": "gpt-5.4-mini-openai-org-N",
  "stream": true,
  "include": ["code_interpreter_call.outputs"],
  "input": [
    { "role": "user", "content": "gere um PDF com um relatório de vendas fictício" },
    { "role": "assistant", "content": "Pronto — gerei o PDF: [vendas.pdf](sandbox:/mnt/data/vendas.pdf)" },
    { "role": "user", "content": "agora um Word com o mesmo conteúdo" }
  ],
  "tools": [
    { "type": "code_interpreter", "container": "cntr_6b227455ac648193aaca58ea8e3e71550deb22a3ae68a…" }
  ]
}
```

Duas diferenças em relação ao primeiro turno:

1. `container` agora é uma **string**: o id do container já criado.
2. `model` não é `gpt-5.4-mini`, e sim o **deployment** que criou o container
   (`gpt-5.4-mini-openai-org-N`).

O motivo da segunda está no proxy. Ele balanceia `gpt-5.4-mini` entre dois deployments, um por
org da OpenAI. **Um container só existe na org que o criou.** Se o balanceador mandar o segundo
turno para a outra org, a resposta é `404 Container with id '...' not found`. Pedir o deployment
pelo nome faz o LiteLLM mandar sempre para a org certa. Comparação de 4 tentativas cada, com um
container de uma das orgs ([`sonda/relatorio_roteamento.json`](sonda/relatorio_roteamento.json)):

| Forma de pedir o mesmo container | Reuso | O que deu errado |
|---|---:|---|
| `container` = id codificado do LiteLLM | 0/4 | 400 `string too long` (máximo 64) |
| `container` = id cru, `model: gpt-5.4-mini` | 3/4 | 404 quando caiu na outra org |
| `previous_response_id` + `container: auto` | 2/4 | 400 `Previous response ... not found` |
| `model` = deployment + `specific_deployment: true` | 0/4 | 429 `No deployments available` |
| **`model` = deployment + id cru** | **4/4** | nada |

No composer do web, a caixa **Roteamento fixo** liga e desliga isso por mensagem
(`pinDeployment`). Desligada, o `model` volta a ser o padrão e o reuso falha em cerca de metade
das tentativas, o que serve para demonstrar o fallback (seção 6.4).

### 2.3 O id codificado do LiteLLM e como decodificamos

O proxy não devolve o `container_id` da OpenAI como ele é. Devolve um id **embrulhado**: `cntr_`
seguido do base64 de um texto com o deployment e o id verdadeiro. O id de 189 caracteres da
sonda, depois de decodificado (o `model_id` real tem `org-N` no lugar do número da org):

```text
cntr_bGl0ZWxsbTpjdXN0b21fbGxtX3Byb3ZpZGVyOm9wZW5haTttb2RlbF9pZDpncHQtNS40LW1pbmktb3BlbmFpLW9yZy0x…
        │
        └─ base64 ─▶ litellm:custom_llm_provider:openai;model_id:gpt-5.4-mini-openai-org-N;container_id:cntr_6b34f3e4760c8191ba57f846…
```

Dois problemas surgem se o servidor repassar esse id:

- A OpenAI aceita **no máximo 64 caracteres** em `tools[0].container`. O id codificado tem 189,
  e a resposta é `400 string too long`.
- O id codificado esconde a informação que importa: **qual deployment criou o container**.

Por isso o servidor abre o id em
[`ProxyIds.decode`](../container-lab-server/src/main/java/io/github/caiomc/containerlab/adapters/shared/openai/ProxyIds.java):

```java
public static Decoded decode(String id) {
    if (isNull(id) || !id.startsWith(PREFIX)) {          // PREFIX = "cntr_"
        return new Decoded(id, null);
    }
    String text = new String(Base64.getDecoder().decode(id.substring(PREFIX.length())), UTF_8);
    if (!text.startsWith(MARKER)) {                      // MARKER = "litellm:"
        return new Decoded(id, null);                    // id da OpenAI direta: segue como está
    }
    for (String part : text.substring(MARKER.length()).split(";")) {
        String key = part.substring(0, part.indexOf(':'));
        String value = part.substring(part.indexOf(':') + 1);
        if ("container_id".equals(key)) raw = value;     // cntr_... cru, até 64 caracteres
        else if ("model_id".equals(key)) deployment = value;   // gpt-5.4-mini-openai-org-N
    }
    return new Decoded(raw, deployment);
}
```

O resultado vira a `ContainerSession` do servidor: `containerId` (o cru) e `deployment`. É o
que o `ChooseContainerUseCase` entrega ao turno seguinte. Ids que não são do LiteLLM (API da
OpenAI direta) passam sem alteração e com `deployment` nulo, e aí o `model` do próximo turno é
o padrão.

---

## 3. Execução: o que acontece lá dentro

### 3.1 O laço do modelo

Dentro de uma única chamada à Responses API, o modelo pode rodar várias vezes o seguinte laço:

1. Escreve um trecho de Python (em stream).
2. A OpenAI executa o trecho no container. O estado persiste entre execuções no mesmo
   container: variáveis na memória, arquivos em `/mnt/data`.
3. A saída (stdout, stderr, erros) volta ao modelo.
4. O modelo decide: escrever mais código ou responder.

No exemplo do relatório, o modelo escreveu um script único com `reportlab`, gravou
`/mnt/data/vendas.pdf` e imprimiu o caminho. Um código típico, no formato que aparece em
[`sonda/1_geracao.json`](sonda/1_geracao.json):

```python
from reportlab.lib.pagesizes import A4
from reportlab.platypus import SimpleDocTemplate, Paragraph, Table

pdf_path = "/mnt/data/vendas.pdf"
# ... monta a tabela de vendas e grava o PDF ...
print(pdf_path)
```

No segundo turno ("agora um Word com o mesmo conteúdo"), o container reaproveitado ainda tinha
o PDF. O modelo listou `/mnt/data`, abriu o PDF com PyMuPDF e montou o .docx a partir dele. É
esse ganho, além do preço, que o reuso dá (seção 6).

### 3.2 Os eventos de streaming, em ordem

Com `"stream": true`, a OpenAI manda eventos SSE. Ordem real medida, em segundos desde o início
([`sonda/relatorio_arquivos.json`](sonda/relatorio_arquivos.json); o evento de anotação, ausente
ali porque o código não gerava arquivo, vem de uma segunda sonda em
[`sonda/relatorio_streaming_anotacao.json`](sonda/relatorio_streaming_anotacao.json)):

| # | Evento | s | O que significa |
|---|---|---:|---|
| 1 | `response.created` e `response.in_progress` | 0,00 | a resposta começou |
| 2 | `response.output_item.added` (item `code_interpreter_call`) | 0,33 | o container existe: traz o `container_id` |
| 3 | `response.code_interpreter_call.in_progress` | 0,33 | a chamada de código começou |
| 4 | `response.code_interpreter_call_code.delta` (vários) | 0,33 | o código chegando, de 1 a 5 caracteres por evento |
| 5 | `response.code_interpreter_call_code.done` | 0,46 | o código inteiro |
| 6 | `response.code_interpreter_call.interpreting` | 0,46 | o container começou a rodar |
| 7 | `response.code_interpreter_call.completed` | 1,69 | terminou de rodar |
| 8 | `response.output_item.done` | 2,07 | o item final, com os **logs** em `outputs` |
| 9 | `response.output_item.added` (item `message`), `response.content_part.added`, `response.output_text.delta` (vários) | 2,07 | a resposta em texto |
| 10 | `response.output_text.annotation.added` | 2,02 | a citação do arquivo (só se o modelo citou) |
| 11 | `response.output_text.done`, `response.content_part.done`, `response.output_item.done` | 2,26 | texto final e anotações completos |
| 12 | `response.completed` | 2,35 | resposta inteira, com `usage` |

Os eventos de código usam o nome `response.code_interpreter_call_code.delta` e `.done` (com
`_code` colado em `call`). Os de estado (`in_progress`, `interpreting`, `completed`) usam
`response.code_interpreter_call.*`. Nos exemplos a seguir o `container_id` está abreviado.

**Item criado (2).** O `container_id` já vem codificado pelo LiteLLM (seção 2.3):

```json
{
  "type": "response.output_item.added",
  "output_index": 0,
  "item": {
    "id": "ci_04da0687ddfa5260006b34f3e4d3f087d2b4e78596884cf9f6",
    "type": "code_interpreter_call",
    "status": "in_progress",
    "code": "",
    "container_id": "cntr_bGl0ZWxsbTpjdXN0b21fbGxtX3Byb3ZpZGVyOm9wZW5haTttb2RlbF9pZDpncHQt…",
    "outputs": []
  },
  "sequence_number": 2,
  "model": "gpt-5.4-mini-openai-org-N"
}
```

**Início da chamada (3):**

```json
{
  "type": "response.code_interpreter_call.in_progress",
  "item_id": "ci_04da0687ddfa5260006b34f3e4d3f087d2b4e78596884cf9f6",
  "output_index": 0,
  "sequence_number": 3,
  "model": "gpt-5.4-mini-openai-org-N"
}
```

**Pedaços do código (4):**

```json
{
  "type": "response.code_interpreter_call_code.delta",
  "delta": "import",
  "item_id": "ci_04da0687ddfa5260006b34f3e4d3f087d2b4e78596884cf9f6",
  "obfuscation": "MxWTNctjNL",
  "output_index": 0,
  "sequence_number": 4,
  "model": "gpt-5.4-mini-openai-org-N"
}
```

**Código completo (5):**

```json
{
  "type": "response.code_interpreter_call_code.done",
  "code": "import csv, os\n\npath = \"/mnt/data/lista.csv\"\nrows = [\n    [\"nome\", \"idade\", \"cidade\"],\n    [\"Ana\", \"28\", \"São Paulo\"],\n    [\"Bruno\", \"34\", \"Rio de Janeiro\"],\n]\nwith open(path, \"w\", newline=\"\", encoding=\"utf-8\") as f:\n    writer = csv.writer(f)\n    writer.writerows(rows)\n\nprint(open(path, encoding=\"utf-8\").read())\n",
  "item_id": "ci_04da0687ddfa5260006b34f3e4d3f087d2b4e78596884cf9f6",
  "output_index": 0,
  "sequence_number": 99,
  "model": "gpt-5.4-mini-openai-org-N"
}
```

**Rodando (6) e terminou (7):** só `type`, `item_id`, `output_index`, `sequence_number` e
`model`, sem corpo:

```json
{ "type": "response.code_interpreter_call.interpreting", "item_id": "ci_04da…", "output_index": 0, "sequence_number": 100, "model": "gpt-5.4-mini-openai-org-N" }
{ "type": "response.code_interpreter_call.completed",    "item_id": "ci_04da…", "output_index": 0, "sequence_number": 101, "model": "gpt-5.4-mini-openai-org-N" }
```

Pontos que costumam surpreender:

- **O código vem em stream, a saída não.** O evento `completed` não traz os logs. A saída do
  Python só aparece inteira no `response.output_item.done` (seção 4.1). Por isso o cartão do
  web mostra "escrevendo…", depois "executando…" e só no fim os logs.
- O tempo entre `interpreting` e `completed` é o da execução. No exemplo medido foi de 1,2 s,
  e o `container-lab-server` mede esse tempo entre `code.started` e `code.completed` (seção 5).
- O proxy repete `model` (o deployment que atendeu) em todos os eventos.
- `obfuscation` é um campo da OpenAI para mascarar o tamanho dos eventos. Pode ser ignorado.

### 3.3 Como o servidor lê o stream

[`CodeInterpreterStreamReader`](../container-lab-server/src/main/java/io/github/caiomc/containerlab/adapters/conversation/openai/mapper/CodeInterpreterStreamReader.java)
recebe cada evento já como JSON e chama o `ModelListener`:

```java
switch (event.path("type").asText()) {
    case "response.output_item.added" -> {
        if (CODE_CALL.equals(item.path("type").asText())) {
            ProxyIds.Decoded container = ProxyIds.decode(item.path("container_id").asText(null));
            listener.onContainer(container.rawId(), container.deployment());
            listener.onCodeStarted(item.path("id").asText());
        }
    }
    case "response.code_interpreter_call_code.delta" -> listener.onCodeDelta(itemId, delta);
    case "response.code_interpreter_call_code.done"  -> listener.onCodeDone(itemId, code);
    case "response.code_interpreter_call.interpreting" -> listener.onCodeRunning(itemId);
    case "response.output_item.done" -> {
        if (CODE_CALL.equals(item.path("type").asText())) {
            listener.onCodeCompleted(item.path("id").asText(), item.path("status").asText(), this.logs(item));
        }
    }
    case "response.output_text.delta" -> listener.onTextDelta(event.path("delta").asText(""));
}
```

Observação: o servidor usa o `response.output_item.done` (e não o
`response.code_interpreter_call.completed`) como sinal de "terminou", porque é nele que os logs
chegam. Os eventos `in_progress`, `completed` e `output_text.annotation.added` são ignorados
no stream. A anotação é lida depois, do objeto final, em `ResponsesResultParser` (seção 4.3).

---

## 4. O que volta: código, logs e arquivos

### 4.1 O item `code_interpreter_call`

No fim da execução, o `response.output_item.done` traz o item completo. Os logs só vêm se a
requisição pediu `include: ["code_interpreter_call.outputs"]`:

```json
{
  "type": "response.output_item.done",
  "output_index": 0,
  "sequence_number": 102,
  "item": {
    "id": "ci_04da0687ddfa5260006b34f3e4d3f087d2b4e78596884cf9f6",
    "type": "code_interpreter_call",
    "status": "completed",
    "code": "import csv, os\n\npath = \"/mnt/data/lista.csv\"\n…",
    "container_id": "cntr_bGl0ZWxsbTpjdXN0b21fbGxtX3Byb3ZpZGVyOm9wZW5haTttb2RlbF9pZDpncHQt…",
    "outputs": [
      { "type": "logs", "logs": "nome,idade,cidade\nAna,28,São Paulo\nBruno,34,Rio de Janeiro\n\n" }
    ]
  },
  "model": "gpt-5.4-mini-openai-org-N"
}
```

| Campo | O que é |
|---|---|
| `code` | O Python que o modelo escreveu e rodou. |
| `outputs[].logs` | stdout e stderr, inteiros, em uma string por saída. |
| `container_id` | O container que rodou o código (no proxy, codificado). |
| `status` | `completed` ou, se falhou, outro valor (o web mostra "falhou"). |

Quando o modelo chama o interpretador várias vezes na mesma resposta, há um item
`code_interpreter_call` por chamada, todos com o mesmo `container_id`.

### 4.2 O texto e a anotação `container_file_citation`

Depois do(s) `code_interpreter_call` vem um item `message`. Se o modelo citou um arquivo do
container no texto, a anotação dá o nome e o id do arquivo. Evento ao vivo e item final, com o
mesmo conteúdo (`container_id` abreviado):

```json
{
  "type": "response.output_text.annotation.added",
  "item_id": "msg_04da0687ddfa5260006b34f3e65c1c87d2a3cf4dd4d0a3dc14",
  "output_index": 1,
  "content_index": 0,
  "annotation_index": 0,
  "annotation": {
    "type": "container_file_citation",
    "container_id": "cntr_bGl0ZWxsbTpjdXN0b21fbGxtX3Byb3ZpZGVyOm9wZW5haTttb2RlbF9pZDpncHQt…",
    "file_id": "cfile_6b34f3e6ae688191b6c8712d15abde78",
    "filename": "lista.csv",
    "start_index": 37,
    "end_index": 64
  },
  "sequence_number": 153,
  "model": "gpt-5.4-mini-openai-org-N"
}
```

O texto que ela anota (`start_index` e `end_index` marcam o `[lista.csv](sandbox:/mnt/data/lista.csv)`):

```text
Pronto — gerei o arquivo [lista.csv](sandbox:/mnt/data/lista.csv).
```

**A anotação só existe quando o modelo cita o arquivo.** Num turno ao vivo da POC o modelo gerou
o PDF e não citou: sem anotação, o arquivo não chega. Por isso as `instructions` do servidor
pedem o link `sandbox:/mnt/data/nome` explicitamente.

O [`ResponsesResultParser`](../container-lab-server/src/main/java/io/github/caiomc/containerlab/adapters/conversation/openai/mapper/ResponsesResultParser.java)
lê o objeto `response` final e junta texto, arquivos citados e o container:

```java
for (JsonNode annotation : content.path("annotations")) {
    if ("container_file_citation".equals(annotation.path("type").asText())) {
        files.add(new GeneratedFile(
                ProxyIds.decode(annotation.path("container_id").asText()).rawId(),   // id cru
                annotation.path("file_id").asText(),
                annotation.path("filename").asText()));
    }
}
```

### 4.3 Como baixamos o arquivo

O guia oficial diz que o conteúdo se baixa com
`GET /v1/containers/{container_id}/files/{file_id}/content`. Pelo proxy da POC esse caminho
dá 403 (seção 1.2), então
[`OpenAiContainerFileAdapter`](../container-lab-server/src/main/java/io/github/caiomc/containerlab/adapters/container/openai/OpenAiContainerFileAdapter.java)
tem dois passos:

```mermaid
flowchart TD
    A["anotação container_file_citation<br/>(container_id cru, file_id, filename)"] --> B["GET /containers/{id}/files/{file}/content"]
    B -- "200" --> D["FileDelivery.DOWNLOAD<br/>bytes do arquivo"]
    B -- "403 (proxy)" --> C["POST /responses no mesmo container<br/>código imprime base64 entre marcadores"]
    C --> E["lê os logs, acha B64BEGIN…B64END<br/>e decodifica"]
    E --> F["FileDelivery.BASE64"]
    C -. "marcador ausente" .-> C
    C -- "3 tentativas sem marcador" --> G["FileUnavailableException<br/>file.failed"]
```

**Passo 1, download oficial:**

```java
OpenAiHttpClient.BinaryResponse download = this.http.download("/containers/" + containerId + "/files/" + fileId + "/content");

if (download.ok()) {
    return new FetchedFile(download.body(), FileDelivery.DOWNLOAD);
}
```

**Passo 2, base64 pelos logs.** Uma segunda chamada à Responses API, no mesmo container e no
mesmo deployment, com `tool_choice: "required"` e o código a executar no `input`:

```json
{
  "model": "gpt-5.4-mini-openai-org-N",
  "instructions": "Você só executa código. Chame o code interpreter uma vez com o código Python da mensagem, copiado sem nenhuma mudança. Não escreva outro código. Depois responda só: feito.",
  "tool_choice": "required",
  "max_output_tokens": 300,
  "include": ["code_interpreter_call.outputs"],
  "tools": [{ "type": "code_interpreter", "container": "cntr_6b34f3e4760c…" }],
  "input": "```python\nimport base64, glob\npath = (glob.glob('/mnt/data/**/lista.csv', recursive=True) or ['/mnt/data/lista.csv'])[0]\nprint('B64BEGIN' + base64.b64encode(open(path, 'rb').read()).decode() + 'B64END')\n```"
}
```

Os logs voltam com o arquivo inteiro entre os marcadores. O adapter corta o trecho e decodifica:

```java
int begin = logs.indexOf(BEGIN);   // "B64BEGIN"
int end = logs.indexOf(END);       // "B64END"

if (begin >= 0 && end > begin) {
    return Base64.getDecoder().decode(logs.substring(begin + BEGIN.length(), end).strip());
}
```

Cuidados do código:

- O nome do arquivo passa por uma lista de caracteres seguros (`[\w\-. ()]+`) antes de ir para
  dentro do Python, porque ele vem de texto do modelo.
- O modelo às vezes troca o código por outro (por exemplo `print("OK")`), então o adapter tenta
  **até 3 vezes**.
- A extração é uma execução a mais: `ContainerFileService` chama `executed(containerId)`, e o
  container ganha mais 20 min de vida.

**O custo do base64**, medido
([`sonda/relatorio_arquivos.json`](sonda/relatorio_arquivos.json) e
[`sonda/relatorio_limites.json`](sonda/relatorio_limites.json)): os logs com o base64 voltam
como contexto para o modelo e são cobrados como tokens de entrada.

| Arquivo | Tokens de entrada | Custo estimado |
|---|---:|---:|
| PDF de 2,3 KB | 3,4 mil | cerca de US$ 0,003 |
| .docx de 37 KB (50,6 mil caracteres de base64) | **35,6 mil** | cerca de US$ 0,027 |

O custo cresce com o tamanho do arquivo, o que inviabiliza imagens e planilhas grandes por esse
caminho. A recomendação registrada em [`achados.md`](achados.md) é liberar no gateway só
`GET /v1/containers/*/files/*/content`: o custo cai a zero e o arquivo chega pelo
`FileDelivery.DOWNLOAD`.

### 4.4 O arquivo chega ao navegador

Com os bytes na mão, o servidor guarda o arquivo em memória e troca o link do texto. Todo link
`sandbox:/mnt/data/nome` da resposta vira `/api/files/{fileId}`, que o `ContainerController`
serve:

```java
// SandboxLinks.rewrite: links = nome do arquivo → "/api/files/{fileId}"
for (Map.Entry<String, String> link : links.entrySet()) {
    result = result.replace("sandbox:/mnt/data/" + link.getKey(), link.getValue());
}
```

```text
antes:  Pronto — gerei o arquivo [lista.csv](sandbox:/mnt/data/lista.csv).
depois: Pronto — gerei o arquivo [lista.csv](/api/files/cfile_6b34f3e6ae688191b6c8712d15abde78).
```

---

## 5. Como exibimos no container-lab-web

O navegador não fala com a OpenAI. Ele abre um WebSocket
(`/ws/conversations/{id}?lastSeq=N`) e recebe **eventos nossos**, numerados por `seq`. O
`TurnRunner` traduz cada evento da OpenAI (seção 3) em um desses eventos, e o
`conversationReducer.ts` do web monta a linha do tempo com eles.

### 5.1 O envelope

```json
{
  "kind": "event",
  "seq": 7,
  "conversationId": "…",
  "turnId": "…",
  "type": "code.delta",
  "at": "2026-12-16T14:03:12.481Z",
  "payload": { "itemId": "ci_04da…", "delta": "from reportlab.lib.pagesizes import A4\nfrom reportlab.platypus import …" }
}
```

Se a conexão cair, o navegador reconecta com `?lastSeq=` e o servidor reenvia só o que faltou
(fluxo 6 em [`sequencias.md`](sequencias.md)).

### 5.2 Mapeamento: OpenAI → WebSocket → tela

| Evento da OpenAI | Evento do nosso WebSocket | O que aparece |
|---|---|---|
| (decisão local antes de chamar) | `container.opening` `{mode, reason, containerId?, pinned, files}` | **Cartão do container**: "abrindo…", novo ou reaproveitado, o porquê |
| `response.output_item.added` (`code_interpreter_call`) | `container.updated` e `container.ready` `{containerId, deployment, reused, expiresAt, reuses}` | Cartão vira "novo" ou "reaproveitado", com id curto, org e hora de expiração. Linha do container no **painel lateral** |
| mesmo evento | `code.started` `{itemId}` | **Bloco de código** aparece vazio, "escrevendo…" |
| `response.code_interpreter_call_code.delta` | `code.delta` `{itemId, delta}` | Código chegando no bloco. O servidor junta os pedaços de 1 a 5 caracteres em grupos de 80 antes de publicar |
| `response.code_interpreter_call_code.done` | `code.done` `{itemId, code}` | O bloco recebe o código inteiro |
| `response.code_interpreter_call.interpreting` | `code.running` `{itemId}` | Status "executando…" |
| `response.output_item.done` (`code_interpreter_call`) | `container.updated` e `code.completed` `{itemId, status, logs, seconds}` | **Saída**: logs sob o código, status "concluído" ou "falhou" e o tempo |
| `response.output_text.delta` | `assistant.delta` `{delta}` | A resposta digitando |
| `container_file_citation` (do objeto final) + download ou base64 | `file.ready` `{fileId, filename, url, bytes, delivery, seconds}` ou `file.failed` | **Lista de arquivos**: link, tamanho e "download oficial" ou "via base64 nos logs" |
| resposta final | `assistant.message` `{text}` | Substitui o texto em stream, já com os links `/api/files/...` |
| `response.completed` | `turn.completed` `{seconds, containerId, reused, inputTokens, outputTokens}` | Rodapé do turno |
| 404/400 de container | `container.fallback` `{containerId, deployment, reason}` | Aviso âmbar no cartão: reuso recusado |
| expiração (relógio local) | `container.updated` `{status: EXPIRED}` | Linha do painel muda para "expirado" |
| qualquer erro do turno | `turn.failed` `{reason, seconds}` | Rodapé de falha |

Os eventos `response.code_interpreter_call.in_progress`, `.completed` e
`response.output_text.annotation.added` não geram evento nosso: o que eles dizem já está coberto
por `code.started`, `code.completed` e `file.ready`.

### 5.3 Sequência completa de um turno, vista do navegador

```mermaid
sequenceDiagram
    participant W as container-lab-web
    participant S as container-lab-server
    participant O as Responses API

    W->>S: user.message {"text": "gere um PDF…", "pinDeployment": true}
    S-->>W: ack {turnId}
    S-->>W: message.user, turn.started
    S-->>W: container.opening {mode: NEW}
    S->>O: POST /responses (container: auto, stream)
    O-->>S: response.output_item.added (container_id)
    S-->>W: container.updated, container.ready {reused: false}
    S-->>W: code.started
    O-->>S: response.code_interpreter_call_code.delta (×N)
    S-->>W: code.delta (grupos de 80 caracteres)
    O-->>S: …code.done, …interpreting
    S-->>W: code.done, code.running
    O-->>S: response.output_item.done (logs)
    S-->>W: container.updated, code.completed {logs, seconds}
    O-->>S: response.output_text.delta (×N), response.completed
    S-->>W: assistant.delta (×N)
    S->>O: traz o arquivo (download ou base64)
    S-->>W: file.ready {url, delivery, bytes}
    S-->>W: assistant.message (links trocados), turn.completed
```

### 5.4 Exemplos de eventos do nosso WebSocket

Os campos e a estrutura vêm do código. Datas, tempos e tamanhos são ilustrativos, calculados para o
exemplo do `lista.csv` (63 bytes com as quebras `\r\n` do módulo `csv`).

Primeiro turno, a escolha do container:

```json
{ "type": "container.opening",
  "payload": { "mode": "NEW", "reason": "primeira execução da conversa" } }
```

O container devolvido pela API, já decodificado:

```json
{ "type": "container.ready",
  "payload": {
    "containerId": "cntr_6b34f3e4760c8191ba57f846…",
    "deployment": "gpt-5.4-mini-openai-org-N",
    "reused": false,
    "status": "ACTIVE",
    "createdAt": "2026-12-16T14:03:09Z",
    "expiresAt": "2026-12-16T14:23:09Z",
    "reuses": 0 } }
```

A saída da execução, que alimenta o bloco de logs:

```json
{ "type": "code.completed",
  "payload": {
    "itemId": "ci_04da0687ddfa5260006b34f3e4d3f087d2b4e78596884cf9f6",
    "status": "completed",
    "logs": ["nome,idade,cidade\nAna,28,São Paulo\nBruno,34,Rio de Janeiro\n\n"],
    "seconds": 1.5 } }
```

O arquivo trazido:

```json
{ "type": "file.ready",
  "payload": {
    "fileId": "cfile_6b34f3e6ae688191b6c8712d15abde78",
    "filename": "lista.csv",
    "containerId": "cntr_6b34f3e4760c8191ba57f846…",
    "url": "/api/files/cfile_6b34f3e6ae688191b6c8712d15abde78",
    "bytes": 63,
    "contentType": "text/csv",
    "delivery": "BASE64",
    "seconds": 2.4 } }
```

Segundo turno, reuso com roteamento fixo:

```json
{ "type": "container.opening",
  "payload": {
    "mode": "REUSE",
    "containerId": "cntr_6b34f3e4760c8191ba57f846…",
    "deployment": "gpt-5.4-mini-openai-org-N",
    "pinned": true,
    "files": ["lista.csv"],
    "reason": "container vivo; roteamento fixo em gpt-5.4-mini-openai-org-N" } }
```

### 5.5 Os componentes

| Componente | O que mostra | Eventos que o alimentam |
|---|---|---|
| [`ContainerCard`](../container-lab-web/src/components/ContainerCard.tsx) | "Container abrindo…", depois "novo" ou "reaproveitado", id curto, org, "roteamento fixo" ou "sem roteamento fixo", arquivos já em `/mnt/data`, aviso de fallback, hora de expiração e reusos | `container.opening`, `container.ready`, `container.fallback` |
| [`CodeBlock`](../container-lab-web/src/components/CodeBlock.tsx) | O Python em stream, o status (escrevendo, executando, concluído, falhou), o tempo e os logs | `code.started`, `code.delta`, `code.done`, `code.running`, `code.completed` |
| [`FileList`](../container-lab-web/src/components/FileList.tsx) | Link de download, tamanho, "download oficial" ou "via base64 nos logs", segundos | `file.ready`, `file.failed` |
| [`ContainerPanel`](../container-lab-web/src/components/ContainerPanel.tsx) | Painel lateral: abertos, execuções, reusos, economia estimada e, por container, org, criado, última atividade e contagem regressiva | `container.updated`, mais `GET /api/conversations/{id}/containers` ao abrir |

O reducer é puro: o mesmo histórico (inclusive o replay após reconexão) sempre produz a mesma
tela. Um trecho:

```ts
case 'code.started':
  return push(state, { kind: 'code', seq: event.seq, itemId: String(p.itemId), code: '', status: 'writing', logs: [] })
case 'code.delta':
  return updateCode(state, String(p.itemId), (code) => ({ ...code, code: code.code + String(p.delta) }))
case 'code.running':
  return updateCode(state, String(p.itemId), (code) => ({ ...code, status: 'running' }))
case 'code.completed':
  return updateCode(state, String(p.itemId), (code) => ({
    ...code,
    status: p.status === 'completed' ? 'completed' : 'failed',
    logs: (p.logs as string[] | undefined) ?? [],
    seconds: p.seconds as number | undefined,
  }))
```

Capturas de tela dos quatro cenários estão em [`screenshots/`](screenshots/): primeiro turno com
container novo, segundo turno com container reaproveitado, arquivos e painel, e o fallback sem
roteamento fixo.

---

## 6. Ciclo de vida e reuso

### 6.1 Expiração: 20 minutos desde o último uso

Pelo [guia oficial](https://developers.openai.com/api/docs/guides/tools-code-interpreter):
um container expira se ficar 20 minutos sem uso, e depois disso usá-lo na Responses API
falha. Os dados são descartados e **não dá para reativar** um container expirado. Qualquer
operação no container renova o `last_active_at`.

Medido no proxy ([`sonda/relatorio_expiracao.json`](sonda/relatorio_expiracao.json)), com dois
containers testados uma única vez cada:

| Ocioso | Resultado |
|---|---|
| 18 min | HTTP 200, o arquivo criado no primeiro turno ainda estava lá |
| 21 min | HTTP 400 `Container is expired.` |

### 6.2 Estados que o servidor guarda

O `container-lab-server` não pergunta o estado à OpenAI (o proxy não deixa). Ele guarda, em
memória, uma [`ContainerSession`](../container-lab-server/src/main/java/io/github/caiomc/containerlab/core/container/domain/model/ContainerSession.java)
por container e calcula o prazo sozinho: `expiresAt = lastActivityAt + 20 min`
(`lab.container.idle-timeout`).

```mermaid
stateDiagram-v2
    [*] --> ACTIVE: primeiro code_interpreter_call do container<br/>opened(): expiresAt = agora + 20 min
    ACTIVE --> ACTIVE: reused(): turno novo achou o container vivo<br/>reuses + 1, expiresAt = agora + 20 min
    ACTIVE --> ACTIVE: executed(): código rodou (inclui extração de arquivo)<br/>executions + 1, expiresAt = agora + 20 min
    ACTIVE --> EXPIRED: agora ≥ expiresAt<br/>(ContainerJanitor a cada 30 s, ou choose())
    ACTIVE --> LOST: API recusou o id (404 ou 400 "container")<br/>lost(motivo)
    EXPIRED --> [*]
    LOST --> [*]
```

O trecho que decide, em
[`ContainerLifecycleService`](../container-lab-server/src/main/java/io/github/caiomc/containerlab/core/container/application/ContainerLifecycleService.java):

```java
// choose(): antes de cada turno
for (ContainerSession session : all) {
    if (session.status().isActive() && !session.usableAt(now)) {
        this.store(session.expired());                  // passou do prazo: marca EXPIRED
    }
}
Optional<ContainerSession> alive = this.sessions.findByConversation(id).stream()
        .filter(session -> session.usableAt(now))       // ACTIVE e now < expiresAt
        .max(Comparator.comparing(ContainerSession::lastActivityAt));

if (alive.isPresent()) {
    return new ContainerChoice.Reuse(session.containerId(), pin ? session.deployment() : null, nomesDosArquivos);
}
return new ContainerChoice.Fresh(this.whyFresh(all));   // "expirou (20 min sem uso)", "recusado", "primeira execução"
```

E a varredura periódica, que faz o painel mostrar "expirado" mesmo sem turno novo
([`ContainerJanitor`](../container-lab-server/src/main/java/io/github/caiomc/containerlab/adapters/container/scheduling/ContainerJanitor.java),
a cada 30 s):

```java
public synchronized List<ContainerSession> expire() {
    Instant now = this.clock.instant();

    return this.sessions.findActive().stream()
            .filter(session -> !session.usableAt(now))
            .map(session -> this.store(session.expired()))   // store() publica container.updated
            .toList();
}
```

### 6.3 O que acontece ao expirar

- **Dentro do servidor:** `status` vira `EXPIRED`, o `container.updated` chega ao painel
  ("expirado", sem contagem regressiva) e o container deixa de ser candidato a reuso.
- **No turno seguinte:** `choose()` não encontra container vivo e devolve `Fresh` com o motivo
  `o container cntr_… expirou (20 min sem uso)`. O cartão mostra "Pedido: container novo" com
  esse texto, e o turno cria outro container com `{"type": "auto"}`.
- **O que se perde:** arquivos em `/mnt/data` e variáveis na memória. O modelo reconstrói o
  que precisa a partir do histórico da conversa (`input`), e os arquivos já trazidos ao servidor
  continuam disponíveis em `/api/files/...` enquanto o servidor estiver de pé.
- **O estado do servidor pode estar errado.** O prazo é uma estimativa local. Se a OpenAI
  considerar o container expirado antes (ou o proxy cair em outra org), o servidor só descobre
  na hora de usar. Daí o fallback.

### 6.4 Fallback quando a API recusa o container

Quando o servidor escolhe `Reuse` mas a API responde `404 Container with id '...' not found`
(outra org) ou `400 Container is expired.`, o `OpenAiCodeInterpreterAdapter` lança
`ContainerUnavailableException`, reconhecendo o erro por status e texto:

```java
return (e.status() == 404 || e.status() == 400) && message.contains("container");
```

O `TurnRunner` então marca o container como `LOST`, avisa o navegador e **roda o turno de novo
com um container novo**, sem o usuário precisar reenviar:

```java
} catch (ContainerUnavailableException e) {
    if (!(choice instanceof ContainerChoice.Reuse reuse)) {
        throw e;
    }
    this.record.lost(reuse.containerId(), e.getMessage());
    this.publish(request, EventType.CONTAINER_FALLBACK, Payloads.of(
            "containerId", reuse.containerId(), "deployment", reuse.deployment(), "reason", e.getMessage()));

    ContainerChoice fresh = new ContainerChoice.Fresh("reuso recusado: " + e.getMessage());
    listener = new TurnListener(request, fresh);
    result = this.model.run(this.modelTurn(request, fresh), listener);
}
```

```mermaid
sequenceDiagram
    participant TR as TurnRunner
    participant CLS as ContainerLifecycleService
    participant O as Responses API
    participant W as container-lab-web

    TR->>CLS: choose() → Reuse(cntr_a)
    TR->>W: container.opening {mode: REUSE}
    TR->>O: POST /responses (container: "cntr_a")
    O-->>TR: 404 Container with id 'cntr_a' not found
    TR->>CLS: lost(cntr_a, motivo) → LOST
    TR->>W: container.fallback {reason}
    TR->>O: POST /responses (container: auto)
    O-->>TR: novo container cntr_b
    TR->>W: container.ready {reused: false}
```

O cartão fica com o aviso âmbar "Reuso recusado (…). Seguiu com um container novo." e o painel
passa a mostrar o `cntr_a` como "recusado" e o `cntr_b` como "ativo". A decisão final do reuso,
na ordem em que o código a toma:

```mermaid
flowchart TD
    A[novo turno] --> B{há container ACTIVE<br/>com expiresAt no futuro?}
    B -- não --> N["Fresh: container: {type: auto}<br/>motivo: primeira execução, expirou ou recusado"]
    B -- sim --> C{roteamento fixo<br/>ligado?}
    C -- sim --> D["Reuse: id cru + model = deployment<br/>reusou em 4/4 na sonda"]
    C -- não --> E["Reuse: id cru + model padrão<br/>reusa em cerca de metade das vezes"]
    D --> F{API aceitou?}
    E --> F
    F -- sim --> G["reused(): reuses + 1, +20 min<br/>container.ready reused: true"]
    F -- "não (404/400)" --> H["lost() + container.fallback<br/>roda de novo como Fresh"]
```

Medido na POC: com roteamento fixo, todos os segundos turnos reaproveitaram (8 conversas); sem
ele, de 8 conversas de dois turnos, 4 caíram no fallback.

### 6.5 Custo por sessão

Preços da [página oficial](https://developers.openai.com/api/docs/pricing), linha "Containers":
**US$ 0,03 (1 GB), 0,12 (4 GB), 0,48 (16 GB) e 1,92 (64 GB) por sessão de 20 minutos por
container.** A página também fala em cobrança por minuto com mínimo de 5 minutos e não explica
como as duas regras se combinam, então a POC usa US$ 0,03 por sessão.

Tokens do `gpt-5.4-mini` no proxy: US$ 0,75 por milhão de entrada e US$ 4,50 por milhão de
saída. Um turno típico ("gere um PDF"): cerca de 2,5 mil tokens de entrada e 1,2 mil de saída,
ou **US$ 0,007 em tokens contra US$ 0,03 do container novo**.

Conversa "PDF e depois Word":

| | Containers abertos | Container | Tokens dos turnos | Base64 dos arquivos | Total |
|---|---:|---:|---:|---:|---:|
| Com roteamento fixo (reuso) | 1 | US$ 0,03 | ~US$ 0,012 | ~US$ 0,030 | ~US$ 0,07 |
| Sem reuso (fallback) | 2 | US$ 0,06 | ~US$ 0,012 | ~US$ 0,030 | ~US$ 0,10 |

O painel lateral mostra a economia como `reusos × US$ 0,03`
(`lab.container.session-price-usd`). O proxy devolve `"cost": null` no `usage`, então todos
esses valores são estimativas pela tabela pública.

---

## 7. Para ir além

- **Rodar a sonda você mesmo:** `scripts/probe_proxy.py` (só biblioteca padrão do Python)
  refaz as medições. O README lista os comandos (`roteamento`, `expiracao`, `arquivos`,
  `limites`).
- **O que a POC não cobre:** upload de arquivo do usuário para o container (depende de
  `/v1/containers/{id}/files` ou `file_ids`, ambos bloqueados no proxy), `network_policy`,
  `expires_after` e tiers de memória acima de `4g`.
- **Próximo passo recomendado:** liberar `GET /v1/containers/*/files/*/content` no gateway. Isso
  elimina o caminho do base64 e o custo da seção 4.3.
- **Em produção:** tratar o container como efêmero (como o guia recomenda), guardar fora dele
  tudo que importa e, como segunda fonte de arquivos, procurar caminhos `/mnt/data/...` nos
  logs e no código quando o modelo esquecer de citar o arquivo.
