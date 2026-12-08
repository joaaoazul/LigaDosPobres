"""Épocas, ponta a ponta, por HTTP.

O que o EpocaServiceTest não vê: a autorização (só o dono, e só quem pode
criar ligas), as listas do gestor e do treinador com as duas épocas, a dívida
antiga a continuar a pagar-se na época terminada, o link público a passar
para a época nova, a corrida de dois pedidos, e a V29 em Postgres.

    python testes-e2e/epocas.py 3
"""
import os, sys, uuid, threading

_aqui = os.path.dirname(os.path.abspath(__file__))
exec(open(os.path.join(_aqui, "e2e.py"), encoding="utf-8").read().split("def correr(")[0])


def euro(valor):
    return round(float(valor), 2)


def correr(ronda):
    sufixo = uuid.uuid4().hex[:8]
    admin = Cliente()
    admin.pedir("POST", "/api/auth/login", {"email": "admin@teste.pt", "password": "passwordsegura1"})
    convite = admin.pedir("POST", "/api/admin/convites", {"nota": "epocas " + sufixo, "diasValidade": 7})
    gestor = Cliente()
    gestor.pedir("POST", "/api/auth/registo", {"codigo": convite["codigo"], "nome": "Gestor " + sufixo,
                                               "email": "epocas-%s@teste.pt" % sufixo, "password": "passwordsegura1"})
    lid = gestor.pedir("POST", "/api/ligas", {"nome": "Liga " + sufixo, "maxEquipas": 8})["id"]
    gestor.pedir("PUT", "/api/ligas/%s/regra-divida" % lid, {
        "valorInscricao": 2, "valorInicial": 1, "incremento": 0, "equipasPorEscalao": 1,
        "valorMaximo": 1, "jornadasPorBloco": 1, "escala": "FORMULA", "cobraTreino": True,
        "cobrancas": [{"nome": "Verão", "jornadaOficial": 9, "tabela": "1-0€\n2-5€"}]})
    eq = {n: gestor.pedir("POST", "/api/ligas/%s/equipas" % lid, {"nome": n, "treinador": "T" + n})["id"]
          for n in ["Alfa", "Bravo", "Charlie"]}
    gestor.pedir("POST", "/api/ligas/%s/equipas/%s/desistencia" % (lid, eq["Charlie"]))

    # O treinador do Alfa tem conta só de treinador (não pode criar ligas).
    convite_t = gestor.pedir("POST", "/api/ligas/%s/equipas/%s/convites-treinador" % (lid, eq["Alfa"]),
                             {"diasValidade": None})
    treinador = Cliente()
    treinador.pedir("POST", "/api/auth/registo-treinador",
                    {"codigo": convite_t["codigo"], "nome": "TAlfa", "email": "talfa-%s@teste.pt" % sufixo,
                     "password": "passwordsegura1"})

    j = gestor.pedir("POST", "/api/ligas/%s/jornadas" % lid)
    gestor.pedir("PUT", "/api/ligas/%s/jornadas/%s/resultados" % (lid, j["id"]), {"equipaId": eq["Alfa"], "pontuacao": 2})
    gestor.pedir("PUT", "/api/ligas/%s/jornadas/%s/resultados" % (lid, j["id"]), {"equipaId": eq["Bravo"], "pontuacao": 6})
    gestor.pedir("POST", "/api/ligas/%s/jornadas/%s/fechar" % (lid, j["id"]))
    codigo = gestor.pedir("POST", "/api/ligas/%s/link-publico" % lid)["codigo"]
    antes_alfa = euro(gestor.pedir("GET", "/api/ligas/%s/equipas/%s/divida" % (lid, eq["Alfa"]))["totalPendente"])
    verificar("o Alfa deve inscrição e o bloco", antes_alfa > 0, antes_alfa)

    # ------------------------------------------------------------ autorização ---
    outro_convite = admin.pedir("POST", "/api/admin/convites", {"nota": "outro " + sufixo, "diasValidade": 7})
    outro = Cliente()
    outro.pedir("POST", "/api/auth/registo", {"codigo": outro_convite["codigo"], "nome": "Outro",
                                              "email": "outro-ep-%s@teste.pt" % sufixo, "password": "passwordsegura1"})
    st, _ = outro.pedir("POST", "/api/ligas/%s/nova-epoca" % lid, {}, bruto=True)
    igual("outro gestor não continua a liga", st, 404)
    st, _ = outro.pedir("GET", "/api/ligas/%s/epocas" % lid, bruto=True)
    igual("nem vê o histórico", st, 404)
    st, _ = treinador.pedir("POST", "/api/ligas/%s/nova-epoca" % lid, {}, bruto=True)
    igual("conta de treinador não cria épocas", st, 403)
    st, _ = gestor.pedir("POST", "/api/ligas/%s/nova-epoca" % lid, {"equipas": [eq["Charlie"]]}, bruto=True)
    igual("desistente não continua", st, 400)
    igual("e nada mudou", gestor.pedir("GET", "/api/ligas/" + lid)["liga"]["estado"], "ATIVA")

    # ------------------------------------------------- dois pedidos ao mesmo tempo ---
    estados = []

    def pedir_epoca():
        estados.append(gestor.pedir("POST", "/api/ligas/%s/nova-epoca" % lid,
                                    {"nome": "Época 2 " + sufixo, "cobrarInscricao": False}, bruto=True))

    fios = [threading.Thread(target=pedir_epoca) for _ in range(2)]
    [f.start() for f in fios]
    [f.join() for f in fios]
    codigos = sorted(st for st, _ in estados)
    igual("só um dos dois pedidos cria a época", codigos, [201, 409])
    nova = next(corpo for st, corpo in estados if st == 201)
    nid = nova["id"]

    ligas = gestor.pedir("GET", "/api/ligas")
    igual("o gestor fica com duas ligas, não três", len(ligas), 2)
    antiga = gestor.pedir("GET", "/api/ligas/" + lid)["liga"]
    igual("a antiga ficou terminada", antiga["estado"], "DESATIVADA")
    igual("e aponta para a nova", antiga["ligaSeguinteId"], nid)
    verificar("com data de fim", antiga["terminadaEm"] is not None)
    igual("a nova aponta para a antiga", nova["ligaAnteriorId"], lid)
    detalhe_nova = gestor.pedir("GET", "/api/ligas/" + nid)
    igual("a nova leva as equipas ativas", sorted(e["nome"] for e in detalhe_nova["equipas"]), ["Alfa", "Bravo"])
    igual("sem jornadas", len(detalhe_nova["jornadas"]), 0)
    regra = gestor.pedir("GET", "/api/ligas/%s/regra-divida" % nid)
    igual("com a regra", euro(regra["valorInscricao"]), 2.0)
    igual("e a cobrança de Verão", [c["nome"] for c in regra["cobrancas"]], ["Verão"])
    novo_alfa = next(e["id"] for e in detalhe_nova["equipas"] if e["nome"] == "Alfa")
    igual("sem inscrição cobrada (o gestor disse que não)",
          euro(gestor.pedir("GET", "/api/ligas/%s/equipas/%s/divida" % (nid, novo_alfa))["totalPendente"]), 0.0)

    st, _ = gestor.pedir("POST", "/api/ligas/%s/nova-epoca" % lid, {}, bruto=True)
    igual("a antiga já não continua outra vez", st, 409)

    # ----------------------------------------------------------- histórico ---
    historico = gestor.pedir("GET", "/api/ligas/%s/epocas" % lid)
    igual("duas épocas, a mais recente em cima", [e["ligaId"] for e in historico], [nid, lid])
    igual("numeradas", [e["numero"] for e in historico], [2, 1])
    igual("quem ganhou a primeira", historico[1]["primeiro"], "Bravo")
    igual("o que falta receber na primeira", euro(historico[1]["porReceber"]) > 0, True)
    igual("o mesmo visto da nova", gestor.pedir("GET", "/api/ligas/%s/epocas" % nid), historico)

    # ------------------------------------------- o treinador e a dívida antiga ---
    minhas = treinador.pedir("GET", "/api/minhas-ligas")
    igual("o treinador vê as duas épocas", sorted(l["id"] for l in minhas), sorted([lid, nid]))
    dividas = treinador.pedir("GET", "/api/minhas-dividas")
    antiga_div = [d for d in dividas["equipas"] if d["ligaId"] == lid]
    igual("a dívida da época antiga continua à vista", euro(antiga_div[0]["totalPendente"]), antes_alfa)
    gestor.pedir("POST", "/api/ligas/%s/equipas/%s/divida/pagar" % (lid, eq["Alfa"]))
    igual("e paga-se na época terminada",
          euro(gestor.pedir("GET", "/api/ligas/%s/equipas/%s/divida" % (lid, eq["Alfa"]))["totalPendente"]), 0.0)

    # -------------------------------------------------------- link público ---
    publica = Cliente().pedir("GET", "/api/publico/ligas/" + codigo)
    igual("o link público mostra a época nova", publica["nome"], "Época 2 " + sufixo)
    igual("ainda sem jornadas", len(publica["jornadas"]), 0)


if __name__ == "__main__":
    rondas = int(sys.argv[1]) if len(sys.argv) > 1 else 1
    for r in range(1, rondas + 1):
        try:
            correr(r)
            print("ronda %d: ok" % r)
        except Exception as e:
            import traceback
            linha = traceback.extract_tb(sys.exc_info()[2])[-1]
            falhas.append("ronda %d rebentou na linha %d (%s): %s" % (r, linha.lineno, linha.line.strip()[:80], e))
            print("ronda %d: REBENTOU linha %d: %s | %s" % (r, linha.lineno, linha.line.strip()[:90], e))
    print("\n%d verificações passaram, %d falharam" % (passou[0], len(falhas)))
    for f in falhas:
        print("  FALHA:", f)
    sys.exit(1 if falhas else 0)
