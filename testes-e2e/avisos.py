"""Avisos de dívida por email, ponta a ponta, por HTTP.

O que o AvisosDeDividaTest não vê: o envio a acontecer mesmo depois do commit,
na fila, com a base de dados a sério; a autorização entre contas; o travão de
um lembrete por dia com pedidos simultâneos.

Sem chave do Resend a aplicação escreve cada email no log ("Email por enviar,
não há chave configurada / para: ... / assunto: ..."). É esse log que este
script lê para saber o que "saiu": aponta QUOTA_LOG para ele.

    QUOTA_LOG=/caminho/app.log python testes-e2e/avisos.py 3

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


def emails_para(endereco):
    """Os assuntos dos emails que saíram para este endereço, pela ordem do log."""
    linhas = open(LOG, encoding="utf-8", errors="replace").read().splitlines()
    assuntos = []
    for i, linha in enumerate(linhas):
        if linha.strip() == "para: " + endereco and i + 1 < len(linhas):
            assunto = linhas[i + 1].strip().removeprefix("assunto: ")
            # O link de confirmação do registo não é um aviso: fica de fora da conta.
            if assunto != "Confirma o teu email na Quota":
                assuntos.append(assunto)
    return assuntos


def esperar_emails(endereco, quantos, segundos=15):
    """A fila envia depois do commit, noutra thread: dá-lhe tempo, até um limite."""
    fim = time.time() + segundos
    while time.time() < fim:
        if len(emails_para(endereco)) >= quantos:
            break
        time.sleep(0.3)
    return emails_para(endereco)


def admin_cliente():
    admin = Cliente()
    admin.pedir("POST", "/api/auth/login", {"email": "admin@teste.pt", "password": "passwordsegura1"})
    return admin


def novo_gestor(admin, sufixo, nome):
    convite = admin.pedir("POST", "/api/admin/convites", {"nota": "avisos " + sufixo, "diasValidade": 7})
    gestor = Cliente()
    gestor.pedir("POST", "/api/auth/registo",
                 {"codigo": convite["codigo"], "nome": nome + " " + sufixo,
                  "email": "%s-%s@teste.pt" % (nome.lower(), sufixo), "password": "passwordsegura1"})
    # Os avisos só vão para emails confirmados: abre o link, como o gestor faria.
    confirmar_email("%s-%s@teste.pt" % (nome.lower(), sufixo))
    return gestor


def montar(gestor, nome):
    """Liga com Alfa e Bravo: o 1.º não paga, o 2.º paga 0,50 por jornada."""
    lid = gestor.pedir("POST", "/api/ligas", {"nome": nome, "maxEquipas": 4})["id"]
    gestor.pedir("PUT", "/api/ligas/%s/regra-divida" % lid, {
        "valorInscricao": 0, "valorInicial": 0, "incremento": 0.5, "equipasPorEscalao": 1,
        "valorMaximo": 2.5, "jornadasPorBloco": 1})
    eq = {}
    for nome_eq in ["Alfa", "Bravo"]:
        eq[nome_eq] = gestor.pedir("POST", "/api/ligas/%s/equipas" % lid,
                                   {"nome": nome_eq, "treinador": "T" + nome_eq})["id"]
    return lid, eq


def treinador_com_conta(gestor, lid, equipa_id, email):
    convite = gestor.pedir("POST", "/api/ligas/%s/equipas/%s/convites-treinador" % (lid, equipa_id),
                           {"diasValidade": None})
    treinador = Cliente()
    treinador.pedir("POST", "/api/auth/registo-treinador",
                    {"codigo": convite["codigo"], "nome": "Treinador Alfa", "email": email,
                     "password": "passwordsegura1"})
    confirmar_email(email)
    return treinador


def jogar(gestor, lid, eq, pontos):
    j = gestor.pedir("POST", "/api/ligas/%s/jornadas" % lid)
    for nome, p in pontos.items():
        gestor.pedir("PUT", "/api/ligas/%s/jornadas/%s/resultados" % (lid, j["id"]),
                     {"equipaId": eq[nome], "pontuacao": p})
    return gestor.pedir("POST", "/api/ligas/%s/jornadas/%s/fechar" % (lid, j["id"]))


ALFA_PERDE = {"Alfa": 1, "Bravo": 4}


def correr(ronda):
    sufixo = uuid.uuid4().hex[:8]
    admin = admin_cliente()
    gestor = novo_gestor(admin, sufixo, "Gestor")
    nome_liga = "Avisos %s" % sufixo
    lid, eq = montar(gestor, nome_liga)
    email_alfa = "alfa-%s@t.pt" % sufixo
    treinador = treinador_com_conta(gestor, lid, eq["Alfa"], email_alfa)

    # --------------------------------------------- desligado por omissão ---
    liga = gestor.pedir("GET", "/api/ligas/" + lid)["liga"]
    igual("liga nova sem avisos", liga["avisosEmail"], False)
    igual("conta nova recebe avisos", treinador.pedir("GET", "/api/auth/avisos")["recebeAvisos"], True)
    jogar(gestor, lid, eq, ALFA_PERDE)
    time.sleep(2)
    igual("com a liga desligada não sai nada", emails_para(email_alfa), [])

    # ------------------------------------------------------- ligados ---
    liga = gestor.pedir("PATCH", "/api/ligas/" + lid, {"avisosEmail": True})
    igual("liga ligada", liga["avisosEmail"], True)
    igual("o PATCH não mexe no resto", liga["pontosTreinoContam"], True)
    jogar(gestor, lid, eq, ALFA_PERDE)
    saidos = esperar_emails(email_alfa, 1)
    igual("um aviso ao treinador de Alfa", saidos, ["%s: Alfa deve 1,00 €" % nome_liga])

    # o treinador desliga: o bloco seguinte já não lhe chega
    igual("treinador desliga", treinador.pedir("PUT", "/api/auth/avisos", {"recebeAvisos": False})["recebeAvisos"], False)
    jogar(gestor, lid, eq, ALFA_PERDE)
    time.sleep(2)
    igual("desligado na conta, nada novo", len(emails_para(email_alfa)), 1)
    treinador.pedir("PUT", "/api/auth/avisos", {"recebeAvisos": True})

    st, _ = treinador.pedir("PUT", "/api/auth/avisos", {}, bruto=True)
    igual("sem o campo é erro, não um desligar", st, 400)
    igual("e não mudou", treinador.pedir("GET", "/api/auth/avisos")["recebeAvisos"], True)

    # ------------------------------------------------------- autorização ---
    intruso = novo_gestor(admin, sufixo, "Intruso")
    st, _ = intruso.pedir("POST", "/api/ligas/%s/lembrete-dividas" % lid, bruto=True)
    igual("lembrete na liga de outro: 404", st, 404)
    st, _ = intruso.pedir("PATCH", "/api/ligas/" + lid, {"avisosEmail": False}, bruto=True)
    igual("ligar avisos na liga de outro: 404", st, 404)
    st, _ = treinador.pedir("POST", "/api/ligas/%s/lembrete-dividas" % lid, bruto=True)
    igual("o treinador não pede lembretes", st, 404)
    st, _ = Cliente().pedir("GET", "/api/auth/avisos", bruto=True)
    igual("sem sessão: 401", st, 401)
    sem_csrf = Cliente()
    sem_csrf.pedir("POST", "/api/auth/login", {"email": email_alfa, "password": "passwordsegura1"})
    sem_csrf.token = lambda: ""
    st, _ = sem_csrf.pedir("PUT", "/api/auth/avisos", {"recebeAvisos": False}, bruto=True)
    igual("sem CSRF: 403", st, 403)
    igual("e continua ligado", treinador.pedir("GET", "/api/auth/avisos")["recebeAvisos"], True)

    # ------------------------------------------------------------ lembrete ---
    r = gestor.pedir("POST", "/api/ligas/%s/lembrete-dividas" % lid)
    igual("um lembrete a caminho", r["aCaminho"], 1)
    igual("Bravo não deve nada", r["semDivida"], 1)
    igual("ninguém sem aviso", r["semAviso"], [])
    saidos = esperar_emails(email_alfa, 2)
    igual("lembrete chegou", saidos[-1], "%s: lembrete, Alfa deve 1,50 €" % nome_liga)
    verificar("a liga guarda quando foi", bool(gestor.pedir("GET", "/api/ligas/" + lid)["liga"]["ultimoLembreteEm"]))
    st, corpo = gestor.pedir("POST", "/api/ligas/%s/lembrete-dividas" % lid, bruto=True)
    igual("segundo lembrete no mesmo dia: 429", st, 429)
    verificar("diz porquê", "20 horas" in (corpo or {}).get("mensagem", ""), corpo)

    # ---------------------------------------- lembretes ao mesmo tempo ---
    # Liga nova em que quem deve não tem conta e outra em que tem: seis
    # pedidos ao mesmo tempo têm de dar exatamente um envio.
    lid2, eq2 = montar(gestor, "Corrida %s" % sufixo)
    email_corrida = "corrida-%s@t.pt" % sufixo
    treinador_com_conta(gestor, lid2, eq2["Alfa"], email_corrida)
    jogar(gestor, lid2, eq2, ALFA_PERDE)
    estados = []

    def pedir():
        c = Cliente()
        c.jar = gestor.jar
        c.opener = gestor.opener
        estados.append(c.pedir("POST", "/api/ligas/%s/lembrete-dividas" % lid2, bruto=True)[0])

    fios = [threading.Thread(target=pedir) for _ in range(6)]
    for f in fios:
        f.start()
    for f in fios:
        f.join()
    igual("um passa, os outros 429", sorted(estados), [200] + [429] * 5)
    time.sleep(2)
    igual("um email só", len(esperar_emails(email_corrida, 1)), 1)

    # sem ninguém que receba: não gasta o travão, e diz a quem lembrar à mão
    lid3, eq3 = montar(gestor, "Sem contas %s" % sufixo)
    jogar(gestor, lid3, eq3, ALFA_PERDE)
    r = gestor.pedir("POST", "/api/ligas/%s/lembrete-dividas" % lid3)
    igual("nenhum a caminho", r["aCaminho"], 0)
    igual("Alfa por lembrar à mão", r["semAviso"], ["Alfa"])
    st, _ = gestor.pedir("POST", "/api/ligas/%s/lembrete-dividas" % lid3, bruto=True)
    igual("não gastou o travão", st, 200)

    # numa liga terminada as dívidas continuam, e o lembrete também
    st, _ = gestor.pedir("POST", "/api/ligas/%s/terminar" % lid2, bruto=True)
    igual("liga terminada", st, 200)
    st, _ = gestor.pedir("POST", "/api/ligas/%s/lembrete-dividas" % lid2, bruto=True)
    igual("terminada mas com lembrete de hoje: 429", st, 429)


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
