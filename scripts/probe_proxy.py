#!/usr/bin/env python3
"""Sonda o proxy da OpenAI: o que o container do code_interpreter permite pela Responses API.

Uso:
    python3 scripts/probe_proxy.py basico          # PDF + docx, /containers, reuso, streaming
    python3 scripts/probe_proxy.py expiracao 21    # dois containers fixos na org-1: reusa um aos N-3 min e outro aos N min ociosos
    python3 scripts/probe_proxy.py arquivos        # download pelo proxy, base64 nos logs, eventos do streaming
    python3 scripts/probe_proxy.py limites         # memory_limit, CPU, disco, rede e custo do base64 de um .docx
    python3 scripts/probe_proxy.py roteamento 4    # compara formas de reusar o container entre as orgs do LiteLLM

Lê OPENAI_API_KEY, OPENAI_BASE_URL e OPENAI_MODEL do ambiente ou do .env da raiz.
Só usa a biblioteca padrão. A chave nunca é impressa nem gravada.
"""
import base64
import json
import os
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
SAIDA = RAIZ / "docs" / "sonda"


def carregar_env():
    arquivo = RAIZ / ".env"
    if arquivo.exists():
        for linha in arquivo.read_text().splitlines():
            if "=" in linha and not linha.startswith("#"):
                k, v = linha.split("=", 1)
                os.environ.setdefault(k.strip(), v.strip())


carregar_env()
CHAVE = os.environ["OPENAI_API_KEY"]
BASE = os.environ.get("OPENAI_BASE_URL", "https://api.openai.com/v1").rstrip("/")
MODELO = os.environ.get("OPENAI_MODEL", "gpt-5.4-mini")


def http(metodo, caminho, corpo=None, stream=False, timeout=240):
    """Devolve (status, content_type, corpo_bytes | linhas_sse)."""
    req = urllib.request.Request(
        BASE + caminho,
        method=metodo,
        data=json.dumps(corpo).encode() if corpo is not None else None,
        headers={"Authorization": "Bearer " + CHAVE, "Content-Type": "application/json"},
    )
    try:
        resp = urllib.request.urlopen(req, timeout=timeout)
    except urllib.error.HTTPError as e:
        resp = e
    tipo = resp.headers.get("content-type", "")
    if stream and resp.status == 200:
        return resp.status, tipo, resp
    return resp.status, tipo, resp.read()


def responder(corpo):
    status, _, dados = http("POST", "/responses", corpo)
    if status != 200:
        raise RuntimeError("HTTP %s: %s" % (status, dados[:300]))
    return json.loads(dados)


def chamadas(resp):
    return [o for o in resp["output"] if o["type"] == "code_interpreter_call"]


def arquivos_de(resp):
    achados = []
    for o in resp["output"]:
        if o["type"] == "message":
            for c in o["content"]:
                for a in c.get("annotations", []):
                    if a.get("type") == "container_file_citation":
                        achados.append((a["container_id"], a["file_id"], a["filename"]))
    return achados


def salvar(nome, obj):
    SAIDA.mkdir(parents=True, exist_ok=True)
    (SAIDA / nome).write_text(json.dumps(obj, indent=2, ensure_ascii=False))


def ferramenta(container="auto"):
    cont = {"type": "auto"} if container == "auto" else container
    return [{"type": "code_interpreter", "container": cont}]


def basico():
    relatorio = {}

    print("1) Responses API gera PDF e docx (container auto)")
    t = time.time()
    r1 = responder({
        "model": MODELO,
        "tools": ferramenta(),
        "tool_choice": "required",
        "include": ["code_interpreter_call.outputs"],
        "input": "Use python para gerar um PDF vendas.pdf (reportlab) com um relatorio de vendas ficticio "
                 "e tambem um vendas.docx (python-docx) com o mesmo conteudo, ambos em /mnt/data.",
    })
    relatorio["1_geracao"] = {
        "status": r1["status"], "segundos": round(time.time() - t, 1), "arquivos": arquivos_de(r1),
        "chamadas": [{"container_id": c["container_id"], "status": c["status"], "tem_outputs": c.get("outputs") is not None}
                     for c in chamadas(r1)],
        "usage": r1.get("usage", {}).get("total_tokens"),
    }
    salvar("1_geracao.json", r1)
    cid = chamadas(r1)[0]["container_id"]
    print("   ", json.dumps(relatorio["1_geracao"], ensure_ascii=False)[:600])

    print("2) /containers e download pelo proxy")
    achados = {}
    rotas = [("GET", "/containers"), ("POST", "/containers"), ("GET", "/containers/" + cid),
             ("GET", "/containers/%s/files" % cid), ("GET", "/files"), ("GET", "/responses/" + r1["id"])]
    cid_arq = arquivos_de(r1)
    if cid_arq:
        rotas.append(("GET", "/containers/%s/files/%s/content" % (cid_arq[0][0], cid_arq[0][1])))
    for metodo, rota in rotas:
        corpo = {"name": "sonda"} if metodo == "POST" else None
        status, tipo, dados = http(metodo, rota, corpo)
        achados["%s %s" % (metodo, rota.replace(cid, "{container}").replace(cid_arq[0][1] if cid_arq else "-", "{file}"))] = \
            "HTTP %s %s %s" % (status, tipo, dados[:80].decode("utf-8", "replace"))
    relatorio["2_containers_api"] = achados
    for k, v in achados.items():
        print("   ", k, "->", v)

    print("3) Reuso: segundo turno com o container explícito")
    r2 = responder({
        "model": MODELO,
        "tools": ferramenta(cid),
        "tool_choice": "required",
        "include": ["code_interpreter_call.outputs"],
        "input": "Rode python: import os; print(sorted(os.listdir('/mnt/data')))",
    })
    c2 = chamadas(r2)
    relatorio["3_reuso_explicito"] = {
        "mesmo_container": all(c["container_id"] == cid for c in c2),
        "container_ids": sorted({c["container_id"] for c in c2}),
        "logs": [o for c in c2 for o in (c.get("outputs") or [])],
    }
    salvar("3_reuso_explicito.json", r2)
    print("   ", json.dumps(relatorio["3_reuso_explicito"], ensure_ascii=False)[:500])

    print("4) previous_response_id com container auto")
    r3 = responder({
        "model": MODELO,
        "tools": ferramenta(),
        "tool_choice": "required",
        "previous_response_id": r1["id"],
        "include": ["code_interpreter_call.outputs"],
        "input": "Rode python: import os; print(sorted(os.listdir('/mnt/data')))",
    })
    c3 = chamadas(r3)
    relatorio["4_previous_response_id"] = {
        "mesmo_container": all(c["container_id"] == cid for c in c3),
        "container_ids": sorted({c["container_id"] for c in c3}),
        "logs": [o for c in c3 for o in (c.get("outputs") or [])],
    }
    salvar("4_previous_response_id.json", r3)
    print("   ", json.dumps(relatorio["4_previous_response_id"], ensure_ascii=False)[:500])

    print("5) Baixar arquivo sem /containers: o código imprime base64")
    codigo = ("import base64,sys; d=open('/mnt/data/vendas.pdf','rb').read(); "
              "print('B64BEGIN'+base64.b64encode(d).decode()+'B64END')")
    r4 = responder({
        "model": MODELO,
        "tools": ferramenta(cid),
        "tool_choice": "required",
        "include": ["code_interpreter_call.outputs"],
        "input": "Execute exatamente este codigo python e nao responda nada alem de OK:\n" + codigo,
    })
    texto = json.dumps([c.get("outputs") for c in chamadas(r4)])
    ok = "B64BEGIN" in texto and "B64END" in texto
    relatorio["5_base64"] = {"funcionou": ok, "tokens": r4.get("usage", {}).get("total_tokens"), "tamanho_logs": len(texto)}
    if ok:
        b64 = texto.split("B64BEGIN")[1].split("B64END")[0]
        pdf = base64.b64decode(b64)
        relatorio["5_base64"]["bytes"] = len(pdf)
        relatorio["5_base64"]["e_pdf"] = pdf[:4] == b"%PDF"
    print("   ", relatorio["5_base64"])

    print("6) Streaming de eventos response.code_interpreter_call.*")
    status, tipo, resp = http("POST", "/responses", {
        "model": MODELO, "stream": True, "tools": ferramenta(cid), "tool_choice": "required",
        "include": ["code_interpreter_call.outputs"],
        "input": "Rode python que imprime os numeros de 1 a 5, um por linha, com um sleep de 0.2s entre eles.",
    }, stream=True)
    eventos, ordem = {}, []
    inicio = time.time()
    if status == 200:
        for linha in resp:
            linha = linha.decode().rstrip("\n")
            if linha.startswith("event: "):
                nome = linha[7:]
                eventos[nome] = eventos.get(nome, 0) + 1
                if not ordem or ordem[-1][0] != nome:
                    ordem.append((nome, round(time.time() - inicio, 2)))
    relatorio["6_streaming"] = {"status": status, "eventos": eventos, "ordem_com_segundos": ordem[:40]}
    print("   ", json.dumps(relatorio["6_streaming"], ensure_ascii=False)[:900])

    salvar("relatorio_basico.json", relatorio)
    print("\nRelatório em docs/sonda/relatorio_basico.json")


def expiracao(minutos):
    """Dois containers no mesmo deployment: um é testado antes do limite de 20 min e o outro depois.

    Cada teste reinicia o relógio de inatividade do container testado, por isso são dois.
    """
    deployment = MODELO + "-openai-org-1"
    marca = "Rode python: open('/mnt/data/marca.txt','w').write('oi')"
    ids = []
    for _ in range(2):
        r = responder({"model": deployment, "tools": ferramenta(), "tool_choice": "required", "input": marca})
        ids.append(decodificar(chamadas(r)[0]["container_id"])[1])
    inicio = time.time()
    resultado = {"deployment": deployment, "containers": ids,
                 "criado_em_utc": time.strftime("%H:%M:%S", time.gmtime(inicio)), "tentativas": []}
    print("containers", ids, "criados; testes em", minutos - 3, "e", minutos, "min")
    for cid, alvo in ((ids[0], minutos - 3), (ids[1], minutos)):
        time.sleep(max(0, inicio + alvo * 60 - time.time()))
        tentativa = tentar({
            "model": deployment, "tools": ferramenta(cid), "tool_choice": "required",
            "include": ["code_interpreter_call.outputs"],
            "input": "Rode python: import os; print(os.path.exists('/mnt/data/marca.txt'))",
        })
        tentativa.update({"container": cid, "ocioso_min": round((time.time() - inicio) / 60, 1)})
        resultado["tentativas"].append(tentativa)
        print(json.dumps(tentativa, ensure_ascii=False)[:400])
        salvar("relatorio_expiracao.json", resultado)

def decodificar(cid):
    """Abre o id do LiteLLM: cntr_<base64 de litellm:...;model_id:X;container_id:cntr_Y>."""
    try:
        bruto = base64.b64decode(cid[5:] + "=" * (-len(cid[5:]) % 4)).decode()
    except Exception:
        return None, cid
    if not bruto.startswith("litellm:"):
        return None, cid
    partes = dict(p.split(":", 1) for p in bruto.split(";"))
    return partes.get("model_id"), partes.get("container_id")


def tentar(corpo):
    t = time.time()
    status, _, dados = http("POST", "/responses", corpo)
    seg = round(time.time() - t, 1)
    if status != 200:
        return {"http": status, "segundos": seg, "erro": dados[:200].decode("utf-8", "replace")}
    r = json.loads(dados)
    c = chamadas(r)
    return {"http": 200, "segundos": seg, "orgs": sorted({decodificar(x["container_id"])[0] for x in c}),
            "containers": sorted({decodificar(x["container_id"])[1] for x in c}),
            "logs": [o.get("logs") for x in c for o in (x.get("outputs") or [])]}


def roteamento(n):
    r1 = responder({
        "model": MODELO, "tools": ferramenta(), "tool_choice": "required",
        "input": "Rode python: open('/mnt/data/marca.txt','w').write('oi')",
    })
    cid = chamadas(r1)[0]["container_id"]
    org, cru = decodificar(cid)
    print("container", cru, "na", org)
    ls = "Rode python: import os; print(os.path.exists('/mnt/data/marca.txt'))"
    variantes = {
        "A_id_codificado": {"model": MODELO, "tools": ferramenta(cid)},
        "B_id_cru": {"model": MODELO, "tools": ferramenta(cru)},
        "C_id_cru_model_deployment": {"model": org, "tools": ferramenta(cru)},
        "D_id_cru_specific_deployment": {"model": org, "tools": ferramenta(cru), "specific_deployment": True},
        "E_previous_response_id": {"model": MODELO, "tools": ferramenta(), "previous_response_id": r1["id"]},
    }
    resultado = {"container": cru, "org_origem": org, "variantes": {}}
    for nome, base in variantes.items():
        tent = []
        for _ in range(n):
            corpo = dict(base, tool_choice="required", include=["code_interpreter_call.outputs"], input=ls)
            tent.append(tentar(corpo))
            print(nome, json.dumps(tent[-1], ensure_ascii=False)[:300])
        ok = sum(1 for t in tent if t["http"] == 200 and t["containers"] == [cru])
        resultado["variantes"][nome] = {"reuso_ok": "%d/%d" % (ok, n), "tentativas": tent}
        salvar("relatorio_roteamento.json", resultado)
    arq = {}
    for rota in ("/containers/" + cid, "/containers/%s/files" % cid):
        status, tipo, dados = http("GET", rota)
        arq["GET " + rota.replace(cid, "{id_codificado}")] = "HTTP %s %s %s" % (status, tipo, dados[:120].decode("utf-8", "replace"))
    resultado["containers_api_com_id_codificado"] = arq
    print(json.dumps(arq, ensure_ascii=False, indent=1))
    salvar("relatorio_roteamento.json", resultado)


def arquivos():
    """Com o deployment fixo: rotas de download pelo proxy, base64 pelos logs e eventos do streaming."""
    deployment = MODELO + "-openai-org-1"
    host = BASE[:-3] if BASE.endswith("/v1") else BASE
    t = time.time()
    r1 = responder({
        "model": deployment, "tools": ferramenta(), "tool_choice": "required",
        "input": "Use python e reportlab para gerar /mnt/data/teste.pdf com uma tabela de vendas ficticia "
                 "de 5 linhas. Responda com o link do arquivo.",
    })
    resultado = {"geracao_segundos": round(time.time() - t, 1), "usage": r1.get("usage", {}).get("total_tokens")}
    cits = arquivos_de(r1)
    cid = chamadas(r1)[0]["container_id"]
    cru = decodificar(cid)[1]
    resultado["anotacoes"] = [{"file_id": f, "filename": n, "container_id_codificado": c == cid} for c, f, n in cits]
    fid = cits[0][1] if cits else "cfile_inexistente"
    rotas = {
        "v1 id cru": BASE + "/containers/%s/files/%s/content" % (cru, fid),
        "v1 id codificado": BASE + "/containers/%s/files/%s/content" % (cid, fid),
        "sem v1 id cru": host + "/containers/%s/files/%s/content" % (cru, fid),
        "passthrough /openai": host + "/openai/v1/containers/%s/files/%s/content" % (cru, fid),
        "v1 files": BASE + "/files/%s/content" % fid,
    }
    resultado["download"] = {}
    for nome, url in rotas.items():
        req = urllib.request.Request(url, headers={"Authorization": "Bearer " + CHAVE})
        try:
            resp = urllib.request.urlopen(req, timeout=60)
        except urllib.error.HTTPError as e:
            resp = e
        corpo = resp.read()
        resultado["download"][nome] = "HTTP %s %s %s" % (resp.status, resp.headers.get("content-type", ""), corpo[:60])
        print(nome, "->", resultado["download"][nome])
    t = time.time()
    codigo = ("import base64; d=open('/mnt/data/teste.pdf','rb').read(); "
              "print('B64BEGIN'+base64.b64encode(d).decode()+'B64END')")
    r2 = responder({
        "model": deployment, "tools": ferramenta(cru), "tool_choice": "required",
        "include": ["code_interpreter_call.outputs"], "max_output_tokens": 300,
        "instructions": "Execute o codigo exatamente como recebido e responda apenas OK.",
        "input": codigo,
    })
    texto = json.dumps([c.get("outputs") for c in chamadas(r2)])
    b64 = texto.split("B64BEGIN")[1].split("B64END")[0] if "B64BEGIN" in texto and "B64END" in texto else ""
    pdf = base64.b64decode(b64) if b64 else b""
    resultado["base64"] = {"segundos": round(time.time() - t, 1), "bytes": len(pdf), "e_pdf": pdf[:4] == b"%PDF",
                           "usage": r2.get("usage")}
    print("base64", resultado["base64"])
    status, tipo, resp = http("POST", "/responses", {
        "model": deployment, "stream": True, "tools": ferramenta(cru), "tool_choice": "required",
        "include": ["code_interpreter_call.outputs"],
        "input": "Rode python que imprime os numeros de 1 a 3 com sleep de 0.5s entre eles.",
    }, stream=True)
    eventos, amostras, inicio = [], {}, time.time()
    for linha in resp:
        linha = linha.decode().strip()
        if linha.startswith("data:") and linha[5:].strip() not in ("", "[DONE]"):
            ev = json.loads(linha[5:])
            tipo_ev = ev.get("type")
            if not eventos or eventos[-1][0] != tipo_ev:
                eventos.append((tipo_ev, round(time.time() - inicio, 2)))
            amostras.setdefault(tipo_ev, json.dumps(ev, ensure_ascii=False)[:400])
    resultado["streaming"] = {"ordem": eventos, "amostras": amostras}
    for e in eventos:
        print("  ", e)
    salvar("relatorio_arquivos.json", resultado)

def limites():
    """memory_limit, recursos e rede do container; custo do base64 de um .docx."""
    dep = MODELO + "-openai-org-1"
    res={}
    info="import os, shutil\nprint('ram_gb', round(os.sysconf('SC_PAGE_SIZE')*os.sysconf('SC_PHYS_PAGES')/2**30,1), 'cpus', os.cpu_count())\nprint('disco', shutil.disk_usage('/mnt/data'))\nimport socket\ntry:\n  socket.create_connection(('pypi.org',443),timeout=5); print('rede: sim')\nexcept Exception as e: print('rede: nao', type(e).__name__)"
    for nome, cont in (("memory_4g", {"type":"auto","memory_limit":"4g"}), ("memory_padrao", {"type":"auto"})):
        for tentativa in range(3):
            try:
                r=responder({"model":dep,"tools":[{"type":"code_interpreter","container":cont}],"tool_choice":"required","include":["code_interpreter_call.outputs"],
                  "input":"Rode exatamente este python:\n"+info+("\n\nDepois use python-docx para gerar /mnt/data/r.docx com um relatorio de vendas ficticio de 2 paginas com tabela." if nome=="memory_padrao" else "")})
                res[nome]={"tentativa":tentativa+1,"logs":[o.get('logs') for c in chamadas(r) for o in (c.get('outputs') or [])]}
                if nome=="memory_padrao": cid=decodificar(chamadas(r)[0]["container_id"])[1]
                break
            except RuntimeError as e:
                res[nome]={"tentativa":tentativa+1,"erro":str(e)[:160]}
                time.sleep(10)
        print(nome, json.dumps(res[nome],ensure_ascii=False)[:400])
    code="import base64, glob\npath = (glob.glob('/mnt/data/**/r.docx', recursive=True) or ['/mnt/data/r.docx'])[0]\nprint('B64BEGIN' + base64.b64encode(open(path, 'rb').read()).decode() + 'B64END')"
    r2=responder({"model":dep,"instructions":"Execute o código exatamente como recebido, sem alterar nada, e responda apenas OK.","tool_choice":"required","max_output_tokens":300,"input":code,"include":["code_interpreter_call.outputs"],"tools":ferramenta(cid)})
    logs=[o.get('logs','') for c in chamadas(r2) for o in (c.get('outputs') or [])]
    res['base64_docx']={"tamanho_logs":sum(len(l) for l in logs),"input_tokens":r2['usage']['input_tokens'],"output_tokens":r2['usage']['output_tokens']}
    print(json.dumps(res['base64_docx']))
    salvar('relatorio_limites.json',res)


if __name__ == "__main__":
    modo = sys.argv[1] if len(sys.argv) > 1 else "basico"
    if modo == "basico":
        basico()
    elif modo == "expiracao":
        expiracao(int(sys.argv[2]) if len(sys.argv) > 2 else 21)
    elif modo == "limites":
        limites()
    elif modo == "arquivos":
        arquivos()
    elif modo == "roteamento":
        roteamento(int(sys.argv[2]) if len(sys.argv) > 2 else 4)
    else:
        sys.exit(__doc__)
