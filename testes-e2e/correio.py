"""O correio que a aplicação "mandou", lido do log.

Sem chave do Resend o EnviadorParaLog escreve cada email no log da aplicação
("para: ... / assunto: ... / texto"). Os guiões que precisam de saber o que
saiu, ou de abrir um link que só vai por email, carregam isto com exec, tal
como carregam o e2e.py, e apontam QUOTA_LOG para o log.
"""
import os, re, sys, time

LOG = os.environ.get("QUOTA_LOG")
if not LOG or not os.path.exists(LOG):
    print("QUOTA_LOG tem de apontar para o log da aplicação (ver LEIA-ME.md).")
    sys.exit(2)


def _linhas():
    return open(LOG, encoding="utf-8", errors="replace").read().splitlines()


def codigos_de_confirmacao(endereco):
    """Os códigos dos links de confirmação de email que foram para este endereço."""
    linhas = _linhas()
    codigos = []
    for i, linha in enumerate(linhas):
        if linha.strip() != "para: " + endereco:
            continue
        for seguinte in linhas[i + 1:i + 12]:
            m = re.search(r"verificar-email\.html\?codigo=([A-Za-z0-9_-]+)", seguinte)
            if m:
                codigos.append(m.group(1))
                break
            if seguinte.strip().startswith("para: "):
                break
    return codigos


def confirmar_email(endereco, segundos=10):
    """Abre o último link de confirmação deste endereço, como quem carrega no email."""
    fim = time.time() + segundos
    while time.time() < fim:
        codigos = codigos_de_confirmacao(endereco)
        if codigos:
            Cliente().pedir("POST", "/api/auth/email/confirmar", {"codigo": codigos[-1]})
            return codigos[-1]
        time.sleep(0.3)
    raise AssertionError("nenhum link de confirmação no log para " + endereco)
