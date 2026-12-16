# Achados: o container da OpenAI pelo proxy da DTA

Medido entre 15 e 16/12/2026 com `gpt-5.4-mini` pelo proxy LiteLLM da DTA (`OPENAI_BASE_URL` do
`.env`). Os números de cada sonda estão em [`docs/sonda/`](sonda/) e podem ser refeitos com
[`scripts/probe_proxy.py`](../scripts/probe_proxy.py). O que vem da documentação oficial da
OpenAI está marcado com a fonte; o resto foi medido aqui.

## Resumo

| Pergunta | Resposta curta |
|---|---|
| Como nasce? | `tools: [{"type": "code_interpreter", "container": {"type": "auto"}}]` na Responses API. Pelo proxy, **só assim**: `POST /v1/containers` devolve 403. |
| Quanto tempo vive? | **20 min sem uso.** Medido: vivo e com o arquivo aos 18 min; aos 21 min, `HTTP 400 Container is expired.` |
| O que cabe? | Padrão (1 GB): 2 CPUs, cerca de 31 GB de disco em `/mnt/data`, **sem rede**. Python com reportlab, python-docx, PyPDF2, PyMuPDF. `memory_limit: "4g"` passou pelo proxy. |
| O que devolve? | Código em stream, logs inteiros no fim da chamada, arquivos como anotação `container_file_citation`. |
| Dá para baixar o arquivo? | **Pelo proxy, não**: `/containers/{id}/files/{file}/content` dá 403. O laboratório traz o arquivo imprimindo base64 nos logs, o que custa tokens (35,6 mil para um .docx de 37 KB). |
| Dá para reaproveitar entre turnos? | **Sim, com roteamento fixo**: mandar o id cru do container e `model` = deployment que o criou (`gpt-5.4-mini-openai-org-1`). 4/4 nas sondas e em todos os turnos da POC. Sem isso, falha cerca de metade das vezes. |
| Quanto custa? | US$ 0,03 por sessão de 20 min de um container de 1 GB, mais os tokens. Num turno típico o container custa 4 vezes os tokens: **o reuso é a economia que importa.** |

## 1. Como o container nasce

- **`container: {"type": "auto"}`** cria um container novo ou reaproveita um ativo usado por um
  `code_interpreter_call` anterior que esteja no contexto do modelo
  ([guia do Code Interpreter](https://developers.openai.com/api/docs/guides/tools-code-interpreter)).
- **Modo explícito:** criar com `POST /v1/containers` e passar o id em `container: "cntr_..."`
  ([guia](https://developers.openai.com/api/docs/guides/tools-code-interpreter),
  [API de containers](https://developers.openai.com/api/reference/resources/containers)).
- **No proxy só existe o automático.** Toda a API `/v1/containers` responde `HTTP 403` com uma
  página HTML (não é erro do LiteLLM, é o gateway na frente dele):

  | Rota | Resposta |
  |---|---|
  | `GET /v1/containers` | 403 `text/html` |
  | `POST /v1/containers` | 403 `text/html` |
  | `GET /v1/containers/{id}` (id cru ou codificado) | 403 `text/html` |
  | `GET /v1/containers/{id}/files` | 403 `text/html` |
  | `GET /v1/containers/{id}/files/{file}/content` (id cru, codificado, sem `/v1`, `/openai/v1`) | 403 `text/html` |
  | `GET /v1/files/{file}/content` | 403 `text/html` |

  Consequência: não dá para criar container antes do turno, listar arquivos, subir arquivo nem
  escolher `expires_after`. Fonte: [`sonda/relatorio_containers_api.json`](sonda/relatorio_containers_api.json),
  [`sonda/relatorio_arquivos.json`](sonda/relatorio_arquivos.json).
- O primeiro turno leva cerca de **9 a 11 s** para gerar um PDF (criação do container + código +
  execução + resposta). O código começa a chegar em 0,3 s.

## 2. Tempo de vida

- **Oficial:** "A container expires if it is not used for 20 minutes"; depois disso usar o
  container na Responses API falha, os dados são descartados e não dá para reativar
  ([guia](https://developers.openai.com/api/docs/guides/tools-code-interpreter)). Qualquer
  operação no container renova o `last_active_at`. Na criação explícita, `expires_after` só
  aceita `anchor: "last_active_at"` ([API](https://developers.openai.com/api/reference/resources/containers)).
- **Medido** ([`sonda/relatorio_expiracao.json`](sonda/relatorio_expiracao.json)): dois
  containers criados às 11:21 UTC na org-1, cada um testado uma vez (o teste renova o relógio):

  | Ocioso | Resultado |
  |---:|---|
  | 18,0 min | HTTP 200, o arquivo criado no primeiro turno ainda estava lá (`True`) |
  | 21,0 min | HTTP 400, `Container is expired.` |

- Cada execução de código renova os 20 min. Na POC o servidor guarda `lastActivityAt` e
  `expiresAt` de cada container e não tenta reusar um que já passou do prazo; se mesmo assim a
  API disser que expirou, o turno cai num container novo (seção 5).

## 3. O que cabe no container

Medido com código rodando dentro dele ([`sonda/relatorio_limites.json`](sonda/relatorio_limites.json)):

| | Padrão (`1g`) | `memory_limit: "4g"` |
|---|---:|---:|
| Memória que o sistema enxerga | 2,9 GB | 5,8 GB |
| CPUs | 2 | 2 |
| Disco em `/mnt/data` | 31,4 GB | 31,4 GB |
| Rede de saída | não (DNS falha) | não |

- **Oficial:** `memory_limit` aceita `1g` (padrão), `4g`, `16g` e `64g` e vale para a vida toda do
  container ([API](https://developers.openai.com/api/reference/resources/containers)). A
  memória medida é a da máquina virtual; o limite de fato é o do tier. A primeira chamada com
  `4g` deu `503 server_is_overloaded`; a segunda passou.
- **Oficial:** a criação explícita aceita `network_policy` (`disabled` ou `allowlist`); no modo
  automático pelo proxy não há como pedir rede.
- Bibliotecas usadas pelo modelo sem instalar nada: `reportlab`, `python-docx`, `PyPDF2`,
  `fitz` (PyMuPDF). Formatos aceitos incluem `.pdf`, `.docx`, `.xlsx`, `.pptx`, `.csv`, `.png`,
  `.zip` ([guia](https://developers.openai.com/api/docs/guides/tools-code-interpreter)).
- Limites que a documentação não informa: tamanho máximo de upload, CPU por tier, tempo
  máximo de uma execução.

## 4. O que devolve

### 4.1 Eventos do streaming

Medido com `"stream": true` ([`sonda/relatorio_arquivos.json`](sonda/relatorio_arquivos.json)),
em segundos desde o início:

| Evento | s | O que traz |
|---|---:|---|
| `response.output_item.added` (item `code_interpreter_call`) | 0,33 | `container_id` (já codificado pelo LiteLLM) e o id da chamada |
| `response.code_interpreter_call.in_progress` | 0,33 | |
| `response.code_interpreter_call_code.delta` | 0,33 | pedaços de 1 a 5 caracteres do código |
| `response.code_interpreter_call_code.done` | 0,46 | o código inteiro |
| `response.code_interpreter_call.interpreting` | 0,46 | começou a rodar |
| `response.code_interpreter_call.completed` | 1,69 | terminou |
| `response.output_item.done` | 2,07 | **os logs**, inteiros, em `outputs[].logs` (com `include: ["code_interpreter_call.outputs"]`) |
| `response.output_text.delta` / `.annotation.added` | 2,07 | a resposta e as anotações dos arquivos |
| `response.completed` | 2,35 | resposta completa com `usage` |

- **O código vem em stream; os logs não.** A saída do Python só aparece quando a execução
  termina. O cartão de código da POC mostra "escrevendo…", "executando…" e depois os logs.
- Cada evento vem com `model` = deployment que atendeu (`gpt-5.4-mini-openai-org-1`).

### 4.2 Arquivos

- **Oficial:** arquivos gerados voltam como anotações `container_file_citation`
  (`container_id`, `file_id`, `filename`) na mensagem, e o conteúdo se baixa em
  `GET /v1/containers/{container_id}/files/{file_id}/content`
  ([guia](https://developers.openai.com/api/docs/guides/tools-code-interpreter),
  [arquivos de container](https://developers.openai.com/api/reference/resources/containers/subresources/files)).
- A anotação só existe quando o modelo **cita o arquivo** no texto (o link
  `sandbox:/mnt/data/nome`). Num dos turnos ao vivo o modelo gerou o PDF e não citou: sem
  anotação, o arquivo não chega. A POC pede a citação nas instruções; numa versão de produção dá
  para procurar caminhos `/mnt/data/...` nos logs e no código como segunda fonte.
- **O download pelo proxy não funciona** (403, tabela da seção 1). Alternativas testadas:

  | Caminho | Funciona? | Custo |
  |---|---|---|
  | `GET /containers/{id}/files/{file}/content` | não (403) | — |
  | Anotação `container_file_citation` sozinha | só dá nome e `file_id`, não os bytes | — |
  | Rodar no mesmo container `print(base64(arquivo))` e ler os logs | **sim**, 4/4 para um .docx de 37 KB e 10/10 para um PDF na sonda; no app, algumas tentativas vieram com o código trocado pelo modelo (`print("OK")`), por isso o adapter tenta até 3 vezes | uma chamada ao modelo por arquivo: PDF de 2,3 KB = 3,4 mil tokens de entrada; .docx de 37 KB = **35,6 mil** (os 50,6 mil caracteres de base64 voltam para o contexto do modelo) |

  A POC usa o download oficial quando o proxy deixar e cai no base64 quando der 403. A
  extração roda no mesmo deployment do container e conta como execução (renova os 20 min).
  **Recomendação:** liberar no gateway só `GET /v1/containers/*/files/*/content`. Isso zera o
  custo de trazer o arquivo e deixa arquivos grandes (imagens, planilhas) viáveis.

### 4.3 Os ids do LiteLLM

- O proxy devolve o `container_id` como `cntr_` + base64 de
  `litellm:custom_llm_provider:openai;model_id:gpt-5.4-mini-openai-org-N;container_id:cntr_...`
  (189 caracteres). O `response.id` também vem embrulhado.
- **A OpenAI aceita no máximo 64 caracteres** em `tools[0].container`: mandar o id codificado de
  volta dá `400 string too long` (0/4 na sonda). É preciso abrir o id e mandar o `cntr_...` cru.
- O `model_id` dentro do id diz **qual deployment (org) criou o container**. É ele que a POC usa
  para fixar o roteamento ([`ProxyIds`](../container-lab-server/src/main/java/io/github/caiomc/containerlab/adapters/shared/openai/ProxyIds.java)).

## 5. Reuso entre turnos

O proxy balanceia `gpt-5.4-mini` entre dois deployments, um por org da OpenAI
(`gpt-5.4-mini-openai-org-1` e `-org-2`, visíveis em `GET /model/info`). **Um container só existe
na org que o criou.** Sonda com um container da org-1, 4 tentativas de cada forma
([`sonda/relatorio_roteamento.json`](sonda/relatorio_roteamento.json)):

| Forma de pedir o mesmo container | Reuso | O que deu errado |
|---|---:|---|
| `container` = id codificado do LiteLLM | 0/4 | 400 `string too long` (máximo 64) |
| `container` = id cru, `model: gpt-5.4-mini` | 3/4 | 404 `Container with id ... not found` quando caiu na org-2 |
| `previous_response_id` + `container: auto` | 2/4 | 400 `Previous response ... not found` na outra org |
| `model` = `gpt-5.4-mini-openai-org-1` + `specific_deployment: true` | 0/4 | 429 `No deployments available for selected model` |
| **`model` = `gpt-5.4-mini-openai-org-1` + id cru** | **4/4** | — |

- **Roteamento fixo = pedir o deployment pelo nome em `model`.** O LiteLLM aceita o
  `model_info.id` do deployment como nome de modelo e não balanceia. Nenhum header ou parâmetro
  extra foi necessário (o `specific_deployment` documentado pelo LiteLLM piorou: 429).
- Na POC, com roteamento fixo, todos os segundos turnos reaproveitaram (8 conversas entre teste
  ao vivo, script e screenshots). Sem roteamento fixo, de 8 conversas de dois turnos, **4 caíram
  no fallback** (404 da outra org → container novo, com o motivo no cartão) e 4 reaproveitaram
  por sorte.
- **O que o reuso ganha além do preço:** no segundo turno ("agora um Word com o mesmo
  conteúdo") o modelo listou `/mnt/data`, abriu o PDF do primeiro turno com PyMuPDF e montou o
  .docx a partir dele. No fallback ele recria os dados a partir do histórico da conversa.
- O histórico vai inteiro no `input` de cada turno (sem `previous_response_id`), porque
  `previous_response_id` também depende de cair na mesma org.

## 6. Custo por sessão de container

- **Oficial** ([preços](https://developers.openai.com/api/docs/pricing), linha "Containers"):
  US$ 0,03 (1 GB), 0,12 (4 GB), 0,48 (16 GB) e 1,92 (64 GB) **por sessão de 20 minutos por
  container**. A mesma página diz que sessões elegíveis são cobradas por minuto, com mínimo de 5
  minutos, e não explica como as duas regras se combinam. A POC usa US$ 0,03 por sessão.
- Tokens do `gpt-5.4-mini` no proxy (`GET /model/info`): US$ 0,75 por milhão de entrada e
  US$ 4,50 por milhão de saída.
- Um turno típico da POC ("gere um PDF"): cerca de 2,5 mil tokens de entrada e 1,2 mil de saída
  = **US$ 0,007 em tokens contra US$ 0,03 do container novo**. Trazer o PDF por base64 soma
  cerca de US$ 0,003; um .docx de 37 KB, US$ 0,027.
- Cada reuso é uma sessão de container que não foi aberta. O painel lateral mostra
  `reusos × US$ 0,03` como economia estimada.

| Conversa "PDF e depois Word" | Containers abertos | Container | Tokens dos turnos | Base64 dos arquivos | Total |
|---|---:|---:|---:|---:|---:|
| Com roteamento fixo (reuso) | 1 | US$ 0,03 | ~US$ 0,012 | ~US$ 0,030 | ~US$ 0,07 |
| Sem reuso (fallback) | 2 | US$ 0,06 | ~US$ 0,012 | ~US$ 0,030 | ~US$ 0,10 |

## 7. O que o proxy suporta

| Recurso | Pelo proxy |
|---|---|
| Responses API com `code_interpreter` e `container: {"type": "auto"}` | ✅ |
| `memory_limit` no container automático | ✅ (`4g` testado) |
| Streaming dos eventos `code_interpreter_call.*` | ✅ |
| `include: ["code_interpreter_call.outputs"]` (logs) | ✅ |
| Anotações `container_file_citation` | ✅ (com `container_id` codificado) |
| Reusar container pelo id cru | ⚠️ só na mesma org; com `model` = deployment, ✅ |
| `previous_response_id` | ⚠️ só na mesma org |
| `/v1/containers` (criar, listar, consultar, arquivos, download) | ❌ 403 HTML |
| `/v1/files` | ❌ 403 HTML |
| `specific_deployment` do LiteLLM | ❌ 429 |

## 8. O que fica de fora ou em aberto

- Upload de arquivo do usuário para o container: depende de `/v1/containers/{id}/files` ou de
  `file_ids` no container automático (que dependem de `/v1/files`): ambos bloqueados.
- Cobrança real: o proxy devolve `"cost": null` no `usage`; os valores acima são estimativas
  pela tabela pública.
- Tempo máximo de uma execução e tamanho máximo dos logs: não documentados; o base64 de 50 KB
  voltou inteiro.
