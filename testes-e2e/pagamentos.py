"""Dados de pagamento da liga e o "Já paguei" do treinador, ponta a ponta.

Como o avisos.py, lê o log da aplicação para saber que emails saíram:

    QUOTA_LOG=/caminho/app.log python testes-e2e/pagamentos.py 3

Corre contra uma base descartável, como os outros: ver LEIA-ME.md.
"""
import os, sys, uuid, time, threading

_aqui = os.path.dirname(os.path.abspath(__file__))
exec(open(os.path.join(_aqui, "e2e.py"), encoding="utf-8").read().split("def correr(")[0])
exec(open(os.path.join(_aqui, "correio.py"), encoding="utf-8").read())

LOG = os.environ.get("QUOTA_LOG")
if not LOG or not os.path.exists(LOG):
    print("QUOTA_LOG tem de apontar para o log da aplicação (ver o topo deste ficheiro).")
    sys.exit(2)

IBAN = "PT50000201231234567890154"  # o exemplo do Banco de Portugal


def emails_para(endereco):
    """(assunto, corpo) de cada email que saiu para este endereço."""
    texto = open(LOG, encoding="utf-8", errors="replace").read()
    saidas = []
    for pedaco in texto.split("Email por enviar")[1:]:
        linhas = pedaco.splitlines()
        # O link de confirmação do registo não é um aviso: fica de fora da conta.
        if (len(linhas) > 2 and linhas[1].strip() == "para: " + endereco
                and linhas[2].strip() != "assunto: Confirma o teu email na Quota"):
            saidas.append((linhas[2].strip().removeprefix("assunto: "), "\n".join(linhas[3:])))
    return saidas


def esperar_emails(endereco, quantos, segundos=15):
    fim = time.time() + segundos
    while time.time() < fim and len(emails_para(endereco)) < quantos:
        time.sleep(0.3)
    return emails_para(endereco)


def admin_cliente():
    admin = Cliente()
    admin.pedir("POST", "/api/auth/login", {"email": "admin@teste.pt", "password": "passwordsegura1"})
    return admin


def novo_gestor(admin, sufixo, nome):
    convite = admin.pedir("POST", "/api/admin/convites", {"nota": "pagamentos " + sufixo, "diasValidade": 7})
    email = "%s-%s@teste.pt" % (nome.lower(), sufixo)
    gestor = Cliente()
    gestor.pedir("POST", "/api/auth/registo",
                 {"codigo": convite["codigo"], "nome": nome + " " + sufixo, "email": email,
                  "password": "passwordsegura1"})
    confirmar_email(email)
    return gestor, email


def treinador(gestor, lid, equipa_id, email):
    convite = gestor.pedir("POST", "/api/ligas/%s/equipas/%s/convites-treinador" % (lid, equipa_id),
                           {"diasValidade": None})
    t = Cliente()
    t.pedir("POST", "/api/auth/registo-treinador",
            {"codigo": convite["codigo"], "nome": "Treinador " + email.split("@")[0], "email": email,
             "password": "passwordsegura1"})
    confirmar_email(email)
    return t


def jogar(gestor, lid, eq, pontos):
    j = gestor.pedir("POST", "/api/ligas/%s/jornadas" % lid)
    for nome, p in pontos.items():
        gestor.pedir("PUT", "/api/ligas/%s/jornadas/%s/resultados" % (lid, j["id"]),
                     {"equipaId": eq[nome], "pontuacao": p})
    gestor.pedir("POST", "/api/ligas/%s/jornadas/%s/fechar" % (lid, j["id"]))


def minha_divida(t, nome_equipa):
    return [d for d in t.pedir("GET", "/api/minhas-dividas")["equipas"] if d["equipaNome"] == nome_equipa][0]


def correr(ronda):
    sufixo = uuid.uuid4().hex[:8]
    admin = admin_cliente()
    gestor, email_gestor = novo_gestor(admin, sufixo, "Gestor")
    lid = gestor.pedir("POST", "/api/ligas", {"nome": "Pagamentos %s" % sufixo, "maxEquipas": 4})["id"]
    gestor.pedir("PUT", "/api/ligas/%s/regra-divida" % lid, {
        "valorInscricao": 0, "valorInicial": 0, "incremento": 0.5, "equipasPorEscalao": 1,
        "valorMaximo": 2.5, "jornadasPorBloco": 1})
    eq = {n: gestor.pedir("POST", "/api/ligas/%s/equipas" % lid, {"nome": n, "treinador": "T" + n})["id"]
          for n in ["Alfa", "Bravo"]}
    email_alfa, email_bravo = "alfa-%s@t.pt" % sufixo, "bravo-%s@t.pt" % sufixo
    t_alfa = treinador(gestor, lid, eq["Alfa"], email_alfa)
    t_bravo = treinador(gestor, lid, eq["Bravo"], email_bravo)

    # ------------------------------------------------- dados de pagamento ---
    liga = gestor.pedir("PUT", "/api/ligas/%s/pagamento" % lid,
                        {"iban": " pt50 0002 0123 1234 5678 9015 4 ", "mbway": "+351 912 345 678",
                         "nota": "Põe o nome da equipa no descritivo"})
    igual("IBAN normalizado e legível", liga["pagamento"]["iban"], "PT50 0002 0123 1234 5678 9015 4")
    igual("MB Way sem indicativo", liga["pagamento"]["mbway"], "912 345 678")
    for corpo, nome in [({"iban": "PT50000201231234567890155"}, "IBAN com algarismo trocado"),
                        ({"mbway": "212345678"}, "MB Way fixo"),
                        ({"nota": "x" * 501}, "nota grande")]:
        st, _ = gestor.pedir("PUT", "/api/ligas/%s/pagamento" % lid, corpo, bruto=True)
        igual("%s: 400" % nome, st, 400)
    igual("um pedido recusado não apagou nada",
          gestor.pedir("GET", "/api/ligas/" + lid)["liga"]["pagamento"]["mbway"], "912 345 678")
    intruso, _ = novo_gestor(admin, sufixo, "Intruso")
    st, _ = intruso.pedir("PUT", "/api/ligas/%s/pagamento" % lid, {"iban": IBAN}, bruto=True)
    igual("outro gestor não mexe: 404", st, 404)
    st, _ = t_alfa.pedir("PUT", "/api/ligas/%s/pagamento" % lid, {"iban": IBAN}, bruto=True)
    igual("o treinador não mexe: 404", st, 404)

    # ------------------------------------- o aviso de bloco leva como pagar ---
    gestor.pedir("PATCH", "/api/ligas/" + lid, {"avisosEmail": True})
    jogar(gestor, lid, eq, {"Alfa": 1, "Bravo": 9})
    jogar(gestor, lid, eq, {"Alfa": 1, "Bravo": 9})
    saidos = esperar_emails(email_alfa, 2)
    igual("dois avisos de bloco", len(saidos), 2)
    verificar("com o IBAN", "IBAN: PT50 0002 0123 1234 5678 9015 4" in saidos[-1][1], saidos[-1][1][:400])
    verificar("e o MB Way", "MB Way: 912 345 678" in saidos[-1][1])

    d = minha_divida(t_alfa, "Alfa")
    igual("o treinador vê como pagar", d["pagamento"]["iban"], "PT50 0002 0123 1234 5678 9015 4")
    verificar("nada avisado ainda", all(b["pagamentoAvisadoEm"] is None for b in d["blocos"]))

    # ---------------------------------------------------------- já paguei ---
    st, _ = t_bravo.pedir("POST", "/api/minhas-dividas/%s/ja-paguei" % d["id"], bruto=True)
    igual("o treinador de outra equipa: 404", st, 404)
    st, _ = gestor.pedir("POST", "/api/minhas-dividas/%s/ja-paguei" % d["id"], bruto=True)
    igual("o gestor não carrega por ele: 404", st, 404)
    st, _ = t_alfa.pedir("POST", "/api/minhas-dividas/%s/ja-paguei" % uuid.uuid4(), bruto=True)
    igual("dívida inventada: 404", st, 404)
    sem_csrf = Cliente()
    sem_csrf.pedir("POST", "/api/auth/login", {"email": email_alfa, "password": "passwordsegura1"})
    sem_csrf.token = lambda: ""
    st, _ = sem_csrf.pedir("POST", "/api/minhas-dividas/%s/ja-paguei" % d["id"], bruto=True)
    igual("sem CSRF: 403", st, 403)
    d_bravo = minha_divida(t_bravo, "Bravo")
    if d_bravo["id"]:
        st, _ = t_bravo.pedir("POST", "/api/minhas-dividas/%s/ja-paguei" % d_bravo["id"], bruto=True)
        igual("Bravo não deve nada: 409", st, 409)

    # seis ao mesmo tempo: um email só ao gestor
    estados = []

    def carregar():
        estados.append(t_alfa.pedir("POST", "/api/minhas-dividas/%s/ja-paguei" % d["id"], bruto=True)[0])

    fios = [threading.Thread(target=carregar) for _ in range(6)]
    for f in fios:
        f.start()
    for f in fios:
        f.join()
    verificar("os pedidos respondem (200, ou 409 se outro ganhou a corrida)",
              all(s in (200, 409) for s in estados) and 200 in estados, estados)
    time.sleep(2)
    saidos = esperar_emails(email_gestor, 1)
    igual("um email só ao gestor", len(saidos), 1)
    igual("assunto", saidos[0][0], "Pagamentos %s: Alfa diz que pagou 1,00 €" % sufixo)

    d = minha_divida(t_alfa, "Alfa")
    verificar("blocos marcados", all(b["pagamentoAvisadoEm"] for b in d["blocos"] if b["estado"] == "PENDENTE"))
    igual("continua tudo por pagar", d["totalPendente"], 1.0)

    # ---------------------------------------------- o gestor vê e decide ---
    dg = gestor.pedir("GET", "/api/ligas/%s/equipas/%s/divida" % (lid, eq["Alfa"]))
    bloco = [b for b in dg["blocos"] if b["estado"] == "PENDENTE"][0]
    verificar("o gestor vê a marca", bool(bloco["pagamentoAvisadoEm"]))
    st, _ = intruso.pedir("POST", "/api/ligas/%s/equipas/%s/divida/blocos/%s/nao-recebi" % (lid, eq["Alfa"], bloco["id"]), bruto=True)
    igual("outro gestor não tira a marca: 404", st, 404)
    dg = gestor.pedir("POST", "/api/ligas/%s/equipas/%s/divida/blocos/%s/nao-recebi" % (lid, eq["Alfa"], bloco["id"]))
    igual("não recebi: marca tirada",
          [b["pagamentoAvisadoEm"] for b in dg["blocos"] if b["id"] == bloco["id"]][0], None)
    t_alfa.pedir("POST", "/api/minhas-dividas/%s/ja-paguei" % d["id"])
    igual("depois de não recebi, pode avisar outra vez: segundo email", len(esperar_emails(email_gestor, 2)), 2)
    gestor.pedir("POST", "/api/ligas/%s/equipas/%s/divida/pagar" % (lid, eq["Alfa"]))
    igual("o gestor confirma: nada por pagar", minha_divida(t_alfa, "Alfa")["totalPendente"], 0.0)

    # ------------------------------------------------------- apagar dados ---
    liga = gestor.pedir("PUT", "/api/ligas/%s/pagamento" % lid, {"iban": "", "mbway": " ", "nota": None})
    igual("tudo vazio apaga", liga["pagamento"], None)
    igual("e o treinador deixa de ver", minha_divida(t_alfa, "Alfa")["pagamento"], None)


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
