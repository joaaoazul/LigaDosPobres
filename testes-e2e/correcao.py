"""Correção de jornadas fechadas, ponta a ponta, por HTTP.

O que o JornadaServiceCorrecaoTest não vê: autorização entre contas, o
treinador a ver a correção, o dinheiro a aparecer na aba das dívidas, o pedido
mal formado, e duas correções ao mesmo tempo (a corrida que lançava os acertos
a dobrar se a jornada não tivesse a coluna corrigida_em).

Corre contra uma base descartável, como os outros: ver LEIA-ME.md.
"""
import os, sys, uuid, threading

# Os mesmos utilitários do e2e.py (Cliente, verificar, igual, euro), sem o
# fluxo dele. Caminho relativo a este ficheiro, para correr em qualquer máquina.
_aqui = os.path.dirname(os.path.abspath(__file__))
exec(open(os.path.join(_aqui, "e2e.py"), encoding="utf-8").read().split("def correr(")[0])


def admin_cliente():
    admin = Cliente()
    admin.pedir("POST", "/api/auth/login", {"email": "admin@teste.pt", "password": "passwordsegura1"})
    return admin


def novo_gestor(admin, sufixo, nome):
    convite = admin.pedir("POST", "/api/admin/convites", {"nota": "correcao " + sufixo, "diasValidade": 7})
    gestor = Cliente()
    gestor.pedir("POST", "/api/auth/registo",
                 {"codigo": convite["codigo"], "nome": nome + " " + sufixo,
                  "email": "%s-%s@teste.pt" % (nome.lower(), sufixo), "password": "passwordsegura1"})
    return gestor


def montar(gestor, sufixo):
    """Liga com 4 equipas, uma por escalão (0 / 0,50 / 1 / 1,50), bloco de 1 jornada."""
    liga = gestor.pedir("POST", "/api/ligas", {"nome": "Correção %s" % sufixo, "maxEquipas": 6})
    lid = liga["id"]
    gestor.pedir("PUT", "/api/ligas/%s/regra-divida" % lid, {
        "valorInscricao": 0, "valorInicial": 0, "incremento": 0.5, "equipasPorEscalao": 1,
        "valorMaximo": 2.5, "jornadasPorBloco": 1})
    equipas = {}
    for nome in ["Alfa", "Bravo", "Charlie", "Delta"]:
        equipas[nome] = gestor.pedir("POST", "/api/ligas/%s/equipas" % lid,
                                     {"nome": nome, "treinador": "T" + nome})["id"]
    return lid, equipas


def jogar(gestor, lid, equipas, pontos):
    j = gestor.pedir("POST", "/api/ligas/%s/jornadas" % lid)
    for nome, p in pontos.items():
        gestor.pedir("PUT", "/api/ligas/%s/jornadas/%s/resultados" % (lid, j["id"]),
                     {"equipaId": equipas[nome], "pontuacao": p})
    return gestor.pedir("POST", "/api/ligas/%s/jornadas/%s/fechar" % (lid, j["id"]))


def total(gestor, lid, equipa_id):
    return euro(gestor.pedir("GET", "/api/ligas/%s/equipas/%s/divida" % (lid, equipa_id))["totalPendente"])


def corrigir(cliente, lid, jid, pontuacoes, ordem=None, bruto=False):
    corpo = {"pontuacoes": [{"equipaId": e, "pontuacao": p} for e, p in pontuacoes],
             "ordem": ordem or []}
    return cliente.pedir("POST", "/api/ligas/%s/jornadas/%s/corrigir" % (lid, jid), corpo, bruto=bruto)


def correr(ronda):
    sufixo = uuid.uuid4().hex[:8]
    admin = admin_cliente()
    gestor = novo_gestor(admin, sufixo, "Gestor")
    lid, eq = montar(gestor, sufixo)

    j1 = jogar(gestor, lid, eq, {"Alfa": 4, "Bravo": 3, "Charlie": 2, "Delta": 1})
    j2 = jogar(gestor, lid, eq, {"Alfa": 4, "Bravo": 3, "Charlie": 2, "Delta": 1})
    igual("antes: Delta deve 3,00", total(gestor, lid, eq["Delta"]), 3.0)

    # ------------------------------------------------ correção da jornada antiga ---
    r = corrigir(gestor, lid, j1["id"], [(eq["Delta"], 10)])
    igual("quatro acertos", len(r["acertos"]), 4)
    igual("sem avisos", r["avisos"], [])
    pos = {x["equipa"]: x["posicao"] for x in r["jornada"]["resultados"]}
    igual("Delta passa a 1.º", pos["Delta"], 1)
    igual("Alfa passa a 2.º", pos["Alfa"], 2)
    igual("Delta: 3,00 - 1,50", total(gestor, lid, eq["Delta"]), 1.5)
    igual("Alfa: 0 + 0,50", total(gestor, lid, eq["Alfa"]), 0.5)
    igual("histórico com uma correção", len(r["jornada"]["correcoes"]), 1)
    verificar("histórico diz o que mudou", "Delta: 1 → 10 pontos" in r["jornada"]["correcoes"][0]["descricao"],
              r["jornada"]["correcoes"][0]["descricao"])
    verificar("jornada marcada como corrigida", bool(r["jornada"]["corrigidaEm"]))

    divida = gestor.pedir("GET", "/api/ligas/%s/equipas/%s/divida" % (lid, eq["Delta"]))
    acerto = [b for b in divida["blocos"] if b["tipo"] == "ACERTO"]
    igual("bloco de acerto na dívida", len(acerto), 1)
    igual("acerto negativo", euro(acerto[0]["valor"]), -1.5)
    igual("acerto com nome da jornada", acerto[0]["nome"], "Acerto da jornada 1 (treino)")

    # o pote continua a bater certo: total = pago + por pagar
    detalhe = gestor.pedir("GET", "/api/ligas/" + lid)
    pote = detalhe["pote"]
    igual("pote soma certo", euro(pote["total"]), euro(euro(pote["pago"]) + euro(pote["porPagar"])))
    igual("pote: 2 jornadas x 3,00", euro(pote["total"]), 6.0)

    # -------------------------------------------------------------- empates ---
    st, corpo = corrigir(gestor, lid, j2["id"], [(eq["Delta"], 4)], bruto=True)
    igual("empate sem ordem recusado", st, 400)
    st, corpo = corrigir(gestor, lid, j2["id"], [(eq["Delta"], 4)], ordem=[eq["Delta"], eq["Alfa"]], bruto=True)
    igual("empate com ordem aceite", st, 200)
    pos = {x["equipa"]: x["posicao"] for x in corpo["jornada"]["resultados"]}
    igual("ordem do gestor respeitada", (pos["Delta"], pos["Alfa"]), (1, 2))
    st, _ = corrigir(gestor, lid, j2["id"], [(eq["Delta"], 0)], ordem=[eq["Delta"]], bruto=True)
    igual("ordem sem empate recusada", st, 400)

    # -------------------------------------------------------- pedidos maus ---
    st, _ = corrigir(gestor, lid, j1["id"], [(eq["Delta"], 10)], bruto=True)
    igual("mesmas pontuações recusadas", st, 400)
    st, _ = gestor.pedir("POST", "/api/ligas/%s/jornadas/%s/corrigir" % (lid, j1["id"]),
                         {"pontuacoes": [{"equipaId": eq["Alfa"]}]}, bruto=True)
    igual("pontuação em falta recusada", st, 400)
    st, _ = corrigir(gestor, lid, j1["id"], [(eq["Alfa"], 1), (eq["Alfa"], 2)], bruto=True)
    igual("equipa repetida recusada", st, 400)
    st, _ = corrigir(gestor, lid, j1["id"], [(eq["Alfa"], -3)], bruto=True)
    igual("pontuação negativa recusada", st, 400)
    st, _ = gestor.pedir("POST", "/api/ligas/%s/jornadas/%s/corrigir" % (lid, j1["id"]), {}, bruto=True)
    igual("corpo vazio recusado", st, 400)
    st, _ = corrigir(gestor, lid, j1["id"], [(str(uuid.uuid4()), 5)], bruto=True)
    igual("equipa desconhecida recusada", st, 400)

    aberta = gestor.pedir("POST", "/api/ligas/%s/jornadas" % lid)
    gestor.pedir("PUT", "/api/ligas/%s/jornadas/%s/resultados" % (lid, aberta["id"]),
                 {"equipaId": eq["Alfa"], "pontuacao": 3})
    st, _ = corrigir(gestor, lid, aberta["id"], [(eq["Alfa"], 5)], bruto=True)
    igual("jornada aberta não se corrige", st, 409)

    # ------------------------------------------------------- autorização ---
    intruso = novo_gestor(admin, sufixo, "Intruso")
    st, _ = corrigir(intruso, lid, j1["id"], [(eq["Alfa"], 9)], bruto=True)
    igual("outro gestor não corrige", st, 404)
    outra_lid, outras = montar(intruso, sufixo + "x")
    st, _ = corrigir(intruso, outra_lid, j1["id"], [(eq["Alfa"], 9)], bruto=True)
    igual("jornada alheia pelo caminho de outra liga", st, 404)
    st, _ = corrigir(Cliente(), lid, j1["id"], [(eq["Alfa"], 9)], bruto=True)
    verificar("sem sessão não corrige", st in (401, 403), st)

    # sem o cabeçalho CSRF
    sem_csrf = Cliente()
    sem_csrf.pedir("POST", "/api/auth/login", {"email": "gestor-%s@teste.pt" % sufixo, "password": "passwordsegura1"})
    sem_csrf.token = lambda: ""
    st, _ = corrigir(sem_csrf, lid, j1["id"], [(eq["Alfa"], 9)], bruto=True)
    igual("sem CSRF recusado", st, 403)

    # o treinador vê a correção, mas não a faz
    convite = gestor.pedir("POST", "/api/ligas/%s/equipas/%s/convites-treinador" % (lid, eq["Delta"]),
                           {"diasValidade": None})
    treinador = Cliente()
    treinador.pedir("POST", "/api/auth/registo-treinador",
                    {"codigo": convite["codigo"], "nome": "TDelta",
                     "email": "tdelta-%s@t.pt" % sufixo, "password": "passwordsegura1"})
    vista = treinador.pedir("GET", "/api/minhas-ligas/" + lid)
    jt = [j for j in vista["jornadas"] if j["id"] == j1["id"]][0]
    igual("treinador vê o histórico", len(jt["correcoes"]), 1)
    igual("treinador não vê os acertos de ninguém", jt["correcoes"][0]["detalheGestor"], None)
    verificar("nem euros na parte pública", "€" not in jt["correcoes"][0]["descricao"], jt["correcoes"][0]["descricao"])
    jg = [j for j in gestor.pedir("GET", "/api/ligas/" + lid)["jornadas"] if j["id"] == j1["id"]][0]
    verificar("gestor vê os acertos", "€" in (jg["correcoes"][0]["detalheGestor"] or ""), jg["correcoes"][0])
    st, _ = corrigir(treinador, lid, j1["id"], [(eq["Alfa"], 9)], bruto=True)
    igual("treinador não corrige", st, 404)
    minhas = treinador.pedir("GET", "/api/minhas-dividas")
    verificar("treinador vê o acerto", any(b["tipo"] == "ACERTO"
                                           for d in minhas["equipas"] for b in d["blocos"]))

    # ------------------------------------------- duas correções ao mesmo tempo ---
    antes_alfa = total(gestor, lid, eq["Alfa"])
    estados = []

    def em_paralelo():
        c = Cliente()
        c.pedir("POST", "/api/auth/login", {"email": "gestor-%s@teste.pt" % sufixo, "password": "passwordsegura1"})
        st, _ = corrigir(c, lid, j1["id"], [(eq["Alfa"], 0)], bruto=True)
        estados.append(st)

    fios = [threading.Thread(target=em_paralelo) for _ in range(6)]
    [f.start() for f in fios]
    [f.join() for f in fios]
    print("   correções simultâneas:", sorted(estados))
    igual("só uma das correções simultâneas passa", estados.count(200), 1)
    verificar("as outras são recusadas sem 500", all(s in (200, 400, 409) for s in estados), estados)
    # Alfa estava em 2.º (0,50) e passa a último (1,50): +1,00 uma vez só.
    igual("acerto lançado uma vez só", total(gestor, lid, eq["Alfa"]), round(antes_alfa + 1.0, 2))

    # ------------------------------------------------------- liga terminada ---
    st, _ = gestor.pedir("POST", "/api/ligas/%s/terminar" % lid, bruto=True)
    igual("liga terminada", st, 200)
    st, _ = corrigir(gestor, lid, j1["id"], [(eq["Bravo"], 50)], bruto=True)
    igual("liga terminada não se corrige", st, 409)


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
