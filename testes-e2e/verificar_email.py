"""Confirmação do email das contas, ponta a ponta, por HTTP.

O que o VerificacaoEmailServiceTest não vê: o link a sair no registo, a página
a confirmar sem sessão, o estado da sessão a mudar sem voltar a entrar, a troca
de email com o login a seguir o endereço novo, a autorização e o CSRF.

    QUOTA_LOG=/caminho/app.log python testes-e2e/verificar_email.py 3

Corre contra uma base descartável, como os outros: ver LEIA-ME.md.
"""
import os, sys, uuid

_aqui = os.path.dirname(os.path.abspath(__file__))
exec(open(os.path.join(_aqui, "e2e.py"), encoding="utf-8").read().split("def correr(")[0])
exec(open(os.path.join(_aqui, "correio.py"), encoding="utf-8").read())


def assuntos_para(endereco):
    linhas = open(LOG, encoding="utf-8", errors="replace").read().splitlines()
    return [linhas[i + 1].strip().removeprefix("assunto: ")
            for i, linha in enumerate(linhas)
            if linha.strip() == "para: " + endereco and i + 1 < len(linhas)]


def correr(ronda):
    sufixo = uuid.uuid4().hex[:8]
    admin = Cliente()
    admin.pedir("POST", "/api/auth/login", {"email": "admin@teste.pt", "password": "passwordsegura1"})
    igual("o admin criado pelo ambiente já vem confirmado",
          admin.pedir("GET", "/api/auth/estado")["emailVerificado"], True)

    # ---------------------------------------------------------- registo ---
    email = "conf-%s@teste.pt" % sufixo
    convite = admin.pedir("POST", "/api/admin/convites", {"nota": "email " + sufixo, "diasValidade": 7})
    gestor = Cliente()
    registado = gestor.pedir("POST", "/api/auth/registo",
                             {"codigo": convite["codigo"], "nome": "Conf " + sufixo, "email": email,
                              "password": "passwordsegura1"})
    igual("conta nova por confirmar", registado["emailVerificado"], False)
    igual("o estado diz o mesmo", gestor.pedir("GET", "/api/auth/estado")["emailVerificado"], False)
    igual("o registo mandou o link", assuntos_para(email), ["Confirma o teu email na Quota"])
    igual("a conta entra na mesma sem confirmar", gestor.pedir("GET", "/api/ligas", bruto=True)[0], 200)

    # --------------------------------------------- abrir o link sem sessão ---
    codigo = codigos_de_confirmacao(email)[-1]
    anonimo = Cliente()
    st, _ = anonimo.pedir("POST", "/api/auth/email/confirmar", {"codigo": "inventado-" + sufixo}, bruto=True)
    igual("código inventado: 400", st, 400)
    st, _ = anonimo.pedir("POST", "/api/auth/email/confirmar", {}, bruto=True)
    igual("sem código: 400", st, 400)

    sem_csrf = Cliente()
    sem_csrf.jar.clear()
    st, _ = sem_csrf.pedir("POST", "/api/auth/email/confirmar", {"codigo": codigo}, bruto=True)
    igual("sem CSRF: 403", st, 403)
    igual("e não confirmou", gestor.pedir("GET", "/api/auth/estado")["emailVerificado"], False)

    st, _ = anonimo.pedir("POST", "/api/auth/email/confirmar", {"codigo": codigo}, bruto=True)
    igual("o link confirma sem sessão", st, 204)
    igual("a sessão aberta vê logo a confirmação", gestor.pedir("GET", "/api/auth/estado")["emailVerificado"], True)
    st, _ = anonimo.pedir("POST", "/api/auth/email/confirmar", {"codigo": codigo}, bruto=True)
    igual("abrir outra vez não dá erro", st, 204)
    igual("reenviar a quem já confirmou", gestor.pedir("POST", "/api/auth/email/reenviar")["resultado"],
          "JA_CONFIRMADO")

    # ------------------------------------------------------- autorização ---
    st, _ = Cliente().pedir("POST", "/api/auth/email/reenviar", bruto=True)
    igual("reenviar sem sessão: 401", st, 401)
    st, _ = Cliente().pedir("POST", "/api/auth/email", {"email": "x-%s@teste.pt" % sufixo,
                                                        "password": "passwordsegura1"}, bruto=True)
    igual("mudar email sem sessão: 401", st, 401)

    # --------------------------------------------------------- mudar email ---
    novo = "certo-%s@teste.pt" % sufixo
    st, _ = gestor.pedir("POST", "/api/auth/email", {"email": novo, "password": "errada123456"}, bruto=True)
    igual("password errada: 400", st, 400)
    st, _ = gestor.pedir("POST", "/api/auth/email", {"email": "admin@teste.pt",
                                                     "password": "passwordsegura1"}, bruto=True)
    igual("email de outra conta: 409", st, 409)
    st, _ = gestor.pedir("POST", "/api/auth/email", {"email": "não é email", "password": "passwordsegura1"},
                         bruto=True)
    igual("email mal escrito: 400", st, 400)
    igual("nada disto mudou o email", gestor.pedir("GET", "/api/auth/estado")["email"], email)

    envio = gestor.pedir("POST", "/api/auth/email", {"email": novo.upper(), "password": "passwordsegura1"})
    # Sem chave do Resend o EnviadorParaLog escreve no log e diz que não saiu.
    igual("mudou e tentou mandar o link", envio["resultado"] in ("ENVIADO", "FALHOU"), True)
    estado = gestor.pedir("GET", "/api/auth/estado")
    igual("email novo em minúsculas", estado["email"], novo)
    igual("o novo está por confirmar", estado["emailVerificado"], False)
    igual("o antigo foi avisado", assuntos_para(email)[-1], "O email da tua conta na Quota mudou")
    igual("o novo recebeu o link", assuntos_para(novo), ["Confirma o teu email na Quota"])

    st, _ = anonimo.pedir("POST", "/api/auth/email/confirmar", {"codigo": codigo}, bruto=True)
    igual("o link do email antigo já não confirma o novo", st, 400)
    igual("continua por confirmar", gestor.pedir("GET", "/api/auth/estado")["emailVerificado"], False)

    confirmar_email(novo)
    igual("o link do novo confirma", gestor.pedir("GET", "/api/auth/estado")["emailVerificado"], True)

    # --------------------------------------------- o login segue o email ---
    st, _ = Cliente().pedir("POST", "/api/auth/login", {"email": email, "password": "passwordsegura1"}, bruto=True)
    igual("o email antigo já não entra", st, 401)
    st, _ = Cliente().pedir("POST", "/api/auth/login", {"email": novo, "password": "passwordsegura1"}, bruto=True)
    igual("o novo entra", st, 200)

    # ----------------------------------------------------------- reenviar ---
    # O travão de três por hora só conta os que saíram; sem chave de email
    # nenhum sai, por isso aqui só se vê que cada pedido manda um link novo.
    # O travão está no VerificacaoEmailServiceTest.
    outro = "reenvio-%s@teste.pt" % sufixo
    gestor.pedir("POST", "/api/auth/email", {"email": outro, "password": "passwordsegura1"})
    gestor.pedir("POST", "/api/auth/email/reenviar")
    igual("reenviar manda outro link", len(codigos_de_confirmacao(outro)), 2)
    primeiro = codigos_de_confirmacao(outro)[0]
    st, _ = anonimo.pedir("POST", "/api/auth/email/confirmar", {"codigo": primeiro}, bruto=True)
    igual("o primeiro link continua a servir", st, 204)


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
