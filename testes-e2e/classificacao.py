"""A classificação do redesenho, ponta a ponta, por HTTP.

A seta (lugares ganhos ou perdidos na última jornada fechada), a coluna
"Última", a zona do jantar (opção da liga) e a lista de quem disse que pagou,
que só o gestor vê.

Corre contra uma base descartável, como os outros: ver LEIA-ME.md.
"""
import os, sys, uuid

_aqui = os.path.dirname(os.path.abspath(__file__))
exec(open(os.path.join(_aqui, "e2e.py"), encoding="utf-8").read().split("def correr(")[0])


def admin_cliente():
    admin = Cliente()
    admin.pedir("POST", "/api/auth/login", {"email": "admin@teste.pt", "password": "passwordsegura1"})
    return admin


def novo_gestor(admin, sufixo):
    convite = admin.pedir("POST", "/api/admin/convites", {"nota": "classificacao " + sufixo, "diasValidade": 7})
    gestor = Cliente()
    gestor.pedir("POST", "/api/auth/registo",
                 {"codigo": convite["codigo"], "nome": "Gestor " + sufixo,
                  "email": "gestor-%s@teste.pt" % sufixo, "password": "passwordsegura1"})
    return gestor


def jogar(gestor, lid, eq, pontos, fechar=True):
    j = gestor.pedir("POST", "/api/ligas/%s/jornadas" % lid)
    for nome, p in pontos.items():
        gestor.pedir("PUT", "/api/ligas/%s/jornadas/%s/resultados" % (lid, j["id"]),
                     {"equipaId": eq[nome], "pontuacao": p})
    if fechar:
        gestor.pedir("POST", "/api/ligas/%s/jornadas/%s/fechar" % (lid, j["id"]))


def por_equipa(classificacao):
    return {linha["equipa"]: linha for linha in classificacao}


def correr(ronda):
    sufixo = uuid.uuid4().hex[:8]
    admin = admin_cliente()
    gestor = novo_gestor(admin, sufixo)
    lid = gestor.pedir("POST", "/api/ligas", {"nome": "Classificação %s" % sufixo, "maxEquipas": 6})["id"]
    gestor.pedir("PUT", "/api/ligas/%s/regra-divida" % lid, {
        "valorInscricao": 10, "valorInicial": 0, "incremento": 0.5, "equipasPorEscalao": 1,
        "valorMaximo": 2.5, "jornadasPorBloco": 1})
    eq = {n: gestor.pedir("POST", "/api/ligas/%s/equipas" % lid, {"nome": n, "treinador": "T" + n})["id"]
          for n in ["Alfa", "Bravo", "Charlie"]}

    # ------------------------------------------------------ zona do jantar ---
    igual("zona: 3 por omissão", gestor.pedir("GET", "/api/ligas/" + lid)["liga"]["zonaJantar"], 3)
    igual("zona: muda para 2", gestor.pedir("PATCH", "/api/ligas/" + lid, {"zonaJantar": 2})["zonaJantar"], 2)
    igual("zona: desliga", gestor.pedir("PATCH", "/api/ligas/" + lid, {"zonaJantar": 0})["zonaJantar"], 0)
    for invalido in [1, 4, -3]:
        st, _ = gestor.pedir("PATCH", "/api/ligas/" + lid, {"zonaJantar": invalido}, bruto=True)
        igual("zona %d recusada" % invalido, st, 400)
    igual("o PATCH sem zona não a mexe",
          gestor.pedir("PATCH", "/api/ligas/" + lid, {"avisosEmail": False})["zonaJantar"], 0)
    igual("zona: guardada", gestor.pedir("GET", "/api/ligas/" + lid)["liga"]["zonaJantar"], 0)

    outro = novo_gestor(admin, sufixo + "x")
    st, _ = outro.pedir("PATCH", "/api/ligas/" + lid, {"zonaJantar": 3}, bruto=True)
    verificar("outro gestor não mexe na zona", st in (403, 404), st)

    # ------------------------------------------------------- seta e última ---
    c = por_equipa(gestor.pedir("GET", "/api/ligas/" + lid)["classificacao"])
    igual("sem jornadas: sem última", c["Alfa"]["ultima"], None)
    igual("sem jornadas: sem seta", c["Alfa"]["variacao"], None)

    jogar(gestor, lid, eq, {"Alfa": 10, "Bravo": 5, "Charlie": 1})
    c = por_equipa(gestor.pedir("GET", "/api/ligas/" + lid)["classificacao"])
    igual("1.ª jornada: última", c["Charlie"]["ultima"], 1)
    igual("1.ª jornada: sem seta", c["Charlie"]["variacao"], None)

    jogar(gestor, lid, eq, {"Alfa": 1, "Bravo": 0, "Charlie": 20})
    c = por_equipa(gestor.pedir("GET", "/api/ligas/" + lid)["classificacao"])
    igual("Charlie sobe dois", c["Charlie"]["variacao"], 2)
    igual("Alfa desce um", c["Alfa"]["variacao"], -1)
    igual("Bravo desce um", c["Bravo"]["variacao"], -1)
    igual("última do Charlie", c["Charlie"]["ultima"], 20)

    jogar(gestor, lid, eq, {"Bravo": 500}, fechar=False)
    c = por_equipa(gestor.pedir("GET", "/api/ligas/" + lid)["classificacao"])
    igual("jornada aberta não mexe na seta", c["Bravo"]["variacao"], -1)
    igual("jornada aberta não mexe na última", c["Bravo"]["ultima"], 0)
    igual("mas conta nos pontos ao vivo", c["Bravo"]["pontos"], 505)
    igual("o pedido só da classificação traz o mesmo",
          por_equipa(gestor.pedir("GET", "/api/ligas/%s/classificacao" % lid))["Charlie"]["variacao"], 2)

    # ------------------------------------------- quem disse que pagou ---
    igual("sem avisos", gestor.pedir("GET", "/api/ligas/" + lid)["pagamentosAvisados"], [])
    convite = gestor.pedir("POST", "/api/ligas/%s/equipas/%s/convites-treinador" % (lid, eq["Alfa"]),
                           {"diasValidade": None})
    t = Cliente()
    t.pedir("POST", "/api/auth/registo-treinador",
            {"codigo": convite["codigo"], "nome": "Treinador " + sufixo,
             "email": "treinador-%s@teste.pt" % sufixo, "password": "passwordsegura1"})
    d = t.pedir("GET", "/api/minhas-dividas")["equipas"][0]
    t.pedir("POST", "/api/minhas-dividas/%s/ja-paguei" % d["id"])

    avisos = gestor.pedir("GET", "/api/ligas/" + lid)["pagamentosAvisados"]
    igual("um aviso", len(avisos), 1)
    igual("da Alfa", avisos[0]["equipa"], "Alfa")
    igual("com o que deve", euro(avisos[0]["valor"]), euro(d["totalPendente"]))

    vista = t.pedir("GET", "/api/minhas-ligas/" + lid)
    igual("o treinador não vê os avisos", vista["pagamentosAvisados"], [])
    igual("o treinador vê a seta", por_equipa(vista["classificacao"])["Charlie"]["variacao"], 2)
    igual("o treinador vê a zona", vista["liga"]["zonaJantar"], 0)
    st, _ = t.pedir("PATCH", "/api/ligas/" + lid, {"zonaJantar": 3}, bruto=True)
    verificar("o treinador não mexe na zona", st in (403, 404), st)
    igual("o treinador sabe qual é a equipa dele", vista["minhasEquipas"], [eq["Alfa"]])
    igual("o gestor não leva minhasEquipas",
          gestor.pedir("GET", "/api/ligas/" + lid)["minhasEquipas"], [])

    # ------------------------------------------- época (estatísticas) ---
    # Só as duas fechadas; a aberta, com os 500 da Bravo, não entra.
    ep = gestor.pedir("GET", "/api/ligas/%s/equipas/%s/epoca" % (lid, eq["Charlie"]))
    igual("época: duas jornadas", len(ep), 2)
    igual("época: pontos", [j["pontos"] for j in ep], [1, 20])
    igual("época: geral", [j["geral"] for j in ep], [3, 1])
    igual("época: lugar na jornada", [j["lugar"] for j in ep], [3, 1])
    igual("época: média", ep[0]["mediaDaLiga"], 5.3)
    igual("época: o treinador vê outra equipa da liga",
          [j["pontos"] for j in t.pedir("GET", "/api/minhas-ligas/%s/equipas/%s/epoca" % (lid, eq["Charlie"]))], [1, 20])
    st, _ = outro.pedir("GET", "/api/ligas/%s/equipas/%s/epoca" % (lid, eq["Charlie"]), bruto=True)
    verificar("época: outro gestor não vê", st == 404, st)
    st, _ = outro.pedir("GET", "/api/minhas-ligas/%s/equipas/%s/epoca" % (lid, eq["Charlie"]), bruto=True)
    verificar("época: quem não treina lá não vê", st == 404, st)
    st, _ = gestor.pedir("GET", "/api/ligas/%s/equipas/%s/epoca" % (lid, uuid.uuid4()), bruto=True)
    verificar("época: equipa de fora, 404", st == 404, st)

    # ------------------------------------------------------ página pública ---
    # A mesma zona e a mesma seta, mas só de jornadas fechadas (a aberta, com
    # os 500 da Bravo, não entra) e sem ids nem treinadores.
    gestor.pedir("PATCH", "/api/ligas/" + lid, {"zonaJantar": 2})
    codigo = gestor.pedir("POST", "/api/ligas/%s/link-publico" % lid)["codigo"]
    publica = Cliente().pedir("GET", "/api/publico/ligas/" + codigo)
    igual("pública: a zona da liga", publica["zonaJantar"], 2)
    p = por_equipa(publica["classificacao"])
    igual("pública: a seta", p["Charlie"]["variacao"], 2)
    igual("pública: a última", p["Charlie"]["ultima"], 20)
    igual("pública: sem a jornada aberta", p["Bravo"]["pontos"], 5)
    igual("pública: só estes campos", sorted(p["Alfa"].keys()),
          ["desistente", "equipa", "pontos", "posicao", "ultima", "variacao"])

    # "Marcar tudo pago" tira o aviso.
    gestor.pedir("POST", "/api/ligas/%s/equipas/%s/divida/pagar" % (lid, eq["Alfa"]))
    igual("pago: o aviso sai", gestor.pedir("GET", "/api/ligas/" + lid)["pagamentosAvisados"], [])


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
