"""Link público da classificação, ponta a ponta, por HTTP.

O que importa aqui é o que NÃO sai: nomes de treinadores, dinheiro, jornadas
abertas. E que um link trocado ou desligado deixa de servir na hora, na
página e na API.

Corre contra uma base descartável, como os outros: ver LEIA-ME.md.
"""
import os, sys, uuid, json
import urllib.request, urllib.error

_aqui = os.path.dirname(os.path.abspath(__file__))
exec(open(os.path.join(_aqui, "e2e.py"), encoding="utf-8").read().split("def correr(")[0])


def anonimo(caminho):
    """Pedido sem sessão nenhuma: (estado, cabeçalhos, corpo em texto)."""
    try:
        with urllib.request.urlopen(API + caminho) as r:
            return r.status, dict(r.headers), r.read().decode()
    except urllib.error.HTTPError as e:
        return e.code, dict(e.headers), e.read().decode()


def admin_cliente():
    admin = Cliente()
    admin.pedir("POST", "/api/auth/login", {"email": "admin@teste.pt", "password": "passwordsegura1"})
    return admin


def novo_gestor(admin, sufixo, nome):
    convite = admin.pedir("POST", "/api/admin/convites", {"nota": "publico " + sufixo, "diasValidade": 7})
    gestor = Cliente()
    gestor.pedir("POST", "/api/auth/registo",
                 {"codigo": convite["codigo"], "nome": nome + " " + sufixo,
                  "email": "%s-%s@teste.pt" % (nome.lower(), sufixo), "password": "passwordsegura1"})
    return gestor


def jogar(gestor, lid, eq, pontos, fechar=True):
    j = gestor.pedir("POST", "/api/ligas/%s/jornadas" % lid)
    for nome, p in pontos.items():
        gestor.pedir("PUT", "/api/ligas/%s/jornadas/%s/resultados" % (lid, j["id"]),
                     {"equipaId": eq[nome], "pontuacao": p})
    if fechar:
        gestor.pedir("POST", "/api/ligas/%s/jornadas/%s/fechar" % (lid, j["id"]))
    return j


def correr(ronda):
    sufixo = uuid.uuid4().hex[:8]
    admin = admin_cliente()
    gestor = novo_gestor(admin, sufixo, "Gestor")
    # Um nome com HTML: tem de sair escapado no título da página.
    nome_liga = 'Liga <b>"Bairro"</b> & %s' % sufixo
    lid = gestor.pedir("POST", "/api/ligas", {"nome": nome_liga, "maxEquipas": 4})["id"]
    gestor.pedir("PUT", "/api/ligas/%s/regra-divida" % lid, {
        "valorInscricao": 7.77, "valorInicial": 0, "incremento": 0.5, "equipasPorEscalao": 1,
        "valorMaximo": 2.5, "jornadasPorBloco": 1})
    treinador_secreto = "Treinadora Secreta %s" % sufixo
    eq = {}
    for nome in ["Alfa", "Bravo"]:
        eq[nome] = gestor.pedir("POST", "/api/ligas/%s/equipas" % lid,
                                {"nome": nome, "treinador": treinador_secreto if nome == "Alfa" else "T" + nome,
                                 "treinadorEmail": "secreto-%s@t.pt" % sufixo if nome == "Alfa" else ""})["id"]
    jogar(gestor, lid, eq, {"Alfa": 10, "Bravo": 5})
    jogar(gestor, lid, eq, {"Alfa": 3, "Bravo": 8})
    jogar(gestor, lid, eq, {"Alfa": 987654, "Bravo": 1}, fechar=False)

    # ------------------------------------------------------- desligado ---
    igual("liga nova sem link", gestor.pedir("GET", "/api/ligas/" + lid)["codigoPublico"], None)

    # -------------------------------------------------------- ligar ---
    codigo = gestor.pedir("POST", "/api/ligas/%s/link-publico" % lid)["codigo"]
    verificar("código grande", len(codigo) >= 32, codigo)
    igual("o detalhe do gestor traz o código", gestor.pedir("GET", "/api/ligas/" + lid)["codigoPublico"], codigo)

    st, cab, corpo = anonimo("/api/publico/ligas/" + codigo)
    igual("sem sessão vê a liga", st, 200)
    dados = json.loads(corpo)
    igual("nome", dados["nome"], nome_liga)
    igual("duas jornadas fechadas, a aberta não", [j["numero"] for j in dados["jornadas"]], [2, 1])
    igual("líder", dados["classificacao"][0]["equipa"], "Alfa")
    igual("pontos do líder", dados["classificacao"][0]["pontos"], 13)
    verificar("sem o nome do treinador", treinador_secreto not in corpo, corpo[:300])
    verificar("sem emails", "@" not in corpo, corpo[:300])
    verificar("sem dinheiro", "7.77" not in corpo and "valor" not in corpo.lower() and "pote" not in corpo.lower(), corpo[:300])
    verificar("sem a jornada aberta", "987654" not in corpo)
    verificar("sem ids", lid not in corpo and eq["Alfa"] not in corpo)
    verificar("fora dos motores de busca (API)", "noindex" in cab.get("X-Robots-Tag", ""), cab)
    verificar("sem cache partilhada", "no-cache" in cab.get("Cache-Control", ""), cab.get("Cache-Control"))

    st, cab, html = anonimo("/l/" + codigo)
    igual("a página abre sem sessão", st, 200)
    verificar("título com o nome, escapado", "<title>Liga &lt;b&gt;&quot;Bairro&quot;&lt;/b&gt; &amp; %s: classificação" % sufixo in html,
              html[html.find("<title>"):html.find("</title>") + 8])
    verificar("og:title para a pré-visualização", 'property="og:title" content="Liga &lt;b&gt;' in html)
    verificar("nenhum HTML do nome por escapar", "<b>\"Bairro\"</b>" not in html)
    verificar("fora dos motores de busca (página)", "noindex" in cab.get("X-Robots-Tag", "") and 'name="robots"' in html)
    verificar("o script da página carrega sem sessão", anonimo("/publica.js")[0] == 200)
    verificar("e o da exportação em PNG", anonimo("/exportar-png.js")[0] == 200)
    verificar("e o da tabela partilhada", anonimo("/classificacao.js")[0] == 200)
    igual("sem logo: 404", anonimo("/api/publico/ligas/%s/logo" % codigo)[0], 404)

    # -------------------------------------------------- treinador e intruso ---
    convite = gestor.pedir("POST", "/api/ligas/%s/equipas/%s/convites-treinador" % (lid, eq["Bravo"]),
                           {"diasValidade": None})
    treinador = Cliente()
    treinador.pedir("POST", "/api/auth/registo-treinador",
                    {"codigo": convite["codigo"], "nome": "TBravo", "email": "tbravo-%s@t.pt" % sufixo,
                     "password": "passwordsegura1"})
    igual("o treinador não recebe o código", treinador.pedir("GET", "/api/minhas-ligas/" + lid)["codigoPublico"], None)
    st, _ = treinador.pedir("POST", "/api/ligas/%s/link-publico" % lid, bruto=True)
    igual("o treinador não gera links", st, 404)
    intruso = novo_gestor(admin, sufixo, "Intruso")
    st, _ = intruso.pedir("POST", "/api/ligas/%s/link-publico" % lid, bruto=True)
    igual("outro gestor não gera", st, 404)
    st, _ = intruso.pedir("DELETE", "/api/ligas/%s/link-publico" % lid, bruto=True)
    igual("outro gestor não desliga", st, 404)
    sem_csrf = Cliente()
    sem_csrf.pedir("POST", "/api/auth/login", {"email": "gestor-%s@teste.pt" % sufixo, "password": "passwordsegura1"})
    sem_csrf.token = lambda: ""
    st, _ = sem_csrf.pedir("DELETE", "/api/ligas/%s/link-publico" % lid, bruto=True)
    igual("sem CSRF: 403", st, 403)
    igual("e o link continua", anonimo("/api/publico/ligas/" + codigo)[0], 200)

    # ----------------------------------------------------------- trocar ---
    novo = gestor.pedir("POST", "/api/ligas/%s/link-publico" % lid)["codigo"]
    verificar("código novo", novo != codigo)
    igual("o antigo morre na API", anonimo("/api/publico/ligas/" + codigo)[0], 404)
    st, _, html_antigo = anonimo("/l/" + codigo)
    igual("o antigo morre na página", st, 404)
    verificar("a página antiga não diz o nome da liga", sufixo not in html_antigo)
    igual("o novo serve", anonimo("/api/publico/ligas/" + novo)[0], 200)

    # ---------------------------------------------- códigos ao calhas ---
    for mau in ["x", "a" * 40, "..%2F..%2Fapi%2Fligas", "%00" * 20, "'or'1'='1'aaaaaaaaaaaaaaa"]:
        # 400 é a firewall do Spring a recusar barras e nulos codificados,
        # antes de chegar à aplicação: também não diz nada.
        verificar("código inventado recusado (%s)" % mau[:12], anonimo("/api/publico/ligas/" + mau)[0] in (400, 404))

    # --------------------------------------------------- liga terminada ---
    gestor.pedir("POST", "/api/ligas/%s/terminar" % lid)
    dados = json.loads(anonimo("/api/publico/ligas/" + novo)[2])
    igual("terminada continua visível", dados["terminada"], True)

    # --------------------------------------------------------- desligar ---
    st, _ = gestor.pedir("DELETE", "/api/ligas/%s/link-publico" % lid, bruto=True)
    igual("desligar: 204", st, 204)
    igual("desligado: API 404", anonimo("/api/publico/ligas/" + novo)[0], 404)
    igual("desligado: página 404", anonimo("/l/" + novo)[0], 404)
    igual("o detalhe volta a null", gestor.pedir("GET", "/api/ligas/" + lid)["codigoPublico"], None)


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
