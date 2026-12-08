"""Notificações push, ponta a ponta, por HTTP.

O que os testes unitários não vêem: a chave VAPID servida, a sessão e o CSRF à
frente dos endpoints, os endereços recusados pelo servidor a sério, e um
aparelho que passa de uma conta para outra. A entrega real a um browser
(cifra, VAPID e o serviço de push) fica para o teste no Edge, descrito em
docs/DESENVOLVIMENTO.md.

Precisa da aplicação arrancada com VAPID_PUBLIC e VAPID_PRIVATE:

    python testes-e2e/push.py 3
"""
import os, sys, uuid

_aqui = os.path.dirname(os.path.abspath(__file__))
exec(open(os.path.join(_aqui, "e2e.py"), encoding="utf-8").read().split("def correr(")[0])

# A chave do browser do exemplo do RFC 8291: é um ponto válido da curva P-256.
P256DH = "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4"
AUTH = "BTBZMqHH6r4Tts7J_aSIgg"


def conta(admin, sufixo, nome):
    convite = admin.pedir("POST", "/api/admin/convites", {"nota": "push " + sufixo, "diasValidade": 7})
    cliente = Cliente()
    cliente.pedir("POST", "/api/auth/registo",
                  {"codigo": convite["codigo"], "nome": nome, "email": "%s-%s@teste.pt" % (nome.lower(), sufixo),
                   "password": "passwordsegura1"})
    return cliente


def subscricao(endpoint, p256dh=P256DH, auth=AUTH):
    return {"endpoint": endpoint, "keys": {"p256dh": p256dh, "auth": auth}}


def correr(ronda):
    sufixo = uuid.uuid4().hex[:8]
    admin = Cliente()
    admin.pedir("POST", "/api/auth/login", {"email": "admin@teste.pt", "password": "passwordsegura1"})
    rui = conta(admin, sufixo, "Rui")
    ana = conta(admin, sufixo, "Ana")
    aparelho = "https://fcm.googleapis.com/fcm/send/e2e-" + sufixo

    # ----------------------------------------------------------- sessão ---
    anonimo = Cliente()
    anonimo.pedir("GET", "/api/auth/estado", bruto=True)  # só para trazer o cookie do CSRF
    st, _ = anonimo.pedir("GET", "/api/push/chave", bruto=True)
    igual("sem sessão não há chave", st, 401)
    st, _ = anonimo.pedir("POST", "/api/push/subscricoes", subscricao(aparelho), bruto=True)
    igual("sem sessão não subscreve", st, 401)

    chave = rui.pedir("GET", "/api/push/chave")
    igual("o push está ligado neste servidor", chave["ligado"], True)
    igual("a chave pública tem 65 bytes", len(chave["chave"]), 87)
    igual("conta nova sem aparelhos", chave["aparelhos"], 0)

    sem_csrf = Cliente()
    sem_csrf.pedir("POST", "/api/auth/login", {"email": "rui-%s@teste.pt" % sufixo, "password": "passwordsegura1"})
    sem_csrf.jar.clear()
    st, _ = sem_csrf.pedir("POST", "/api/push/subscricoes", subscricao(aparelho), bruto=True)
    verificar("sem CSRF nem sessão: recusado", st in (401, 403), st)

    # --------------------------------------------------- endereços maus ---
    for mau in ["http://fcm.googleapis.com/fcm/send/x", "https://localhost:8081/actuator/health",
                "https://169.254.169.254/latest/meta-data", "https://fcm.googleapis.com.atacante.pt/x"]:
        st, _ = rui.pedir("POST", "/api/push/subscricoes", subscricao(mau), bruto=True)
        igual("recusa " + mau, st, 400)
    st, _ = rui.pedir("POST", "/api/push/subscricoes", subscricao(aparelho, p256dh="nao-e-uma-chave"), bruto=True)
    igual("recusa chave estragada", st, 400)
    st, _ = rui.pedir("POST", "/api/push/subscricoes", {"endpoint": aparelho}, bruto=True)
    igual("recusa sem chaves", st, 400)
    igual("nada ficou guardado", rui.pedir("GET", "/api/push/chave")["aparelhos"], 0)

    # ------------------------------------------------------ subscrever ---
    st, _ = rui.pedir("POST", "/api/push/subscricoes", subscricao(aparelho), bruto=True)
    igual("subscreve", st, 204)
    st, _ = rui.pedir("POST", "/api/push/subscricoes", subscricao(aparelho), bruto=True)
    igual("a mesma outra vez", st, 204)
    igual("e não se repete", rui.pedir("GET", "/api/push/chave")["aparelhos"], 1)

    st, _ = ana.pedir("DELETE", "/api/push/subscricoes", {"endpoint": aparelho}, bruto=True)
    igual("desligar o aparelho de outra conta responde na mesma", st, 204)
    igual("mas não o apaga", rui.pedir("GET", "/api/push/chave")["aparelhos"], 1)

    ana.pedir("POST", "/api/push/subscricoes", subscricao(aparelho))
    igual("o aparelho passa para quem lá entrou", ana.pedir("GET", "/api/push/chave")["aparelhos"], 1)
    igual("e sai da conta anterior", rui.pedir("GET", "/api/push/chave")["aparelhos"], 0)

    st, _ = ana.pedir("DELETE", "/api/push/subscricoes", {"endpoint": aparelho}, bruto=True)
    igual("desliga", st, 204)
    igual("sem aparelhos", ana.pedir("GET", "/api/push/chave")["aparelhos"], 0)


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
