"""Bocas, medalhas e frente a frente, ponta a ponta, por HTTP.

O que os testes unitários não vêem: quem entra na conversa de uma liga pela
sessão a sério (o gestor, os treinadores com conta ligada, ninguém de fora,
nem pelo link público), o CSRF à frente das escritas, a V30 na base de dados
(reações únicas, apagar em cascata) e os endereços das medalhas e do frente a
frente para cada papel.

    python testes-e2e/bocas.py 3
"""
import os, sys, uuid

_aqui = os.path.dirname(os.path.abspath(__file__))
exec(open(os.path.join(_aqui, "e2e.py"), encoding="utf-8").read().split("def correr(")[0])


def conta(admin, sufixo, nome):
    convite = admin.pedir("POST", "/api/admin/convites", {"nota": "bocas " + sufixo, "diasValidade": 7})
    cliente = Cliente()
    cliente.pedir("POST", "/api/auth/registo",
                  {"codigo": convite["codigo"], "nome": nome, "email": "%s-%s@teste.pt" % (nome.lower(), sufixo),
                   "password": "passwordsegura1"})
    return cliente


def treinador(gestor, liga, equipa, sufixo, nome):
    convite = gestor.pedir("POST", "/api/ligas/%s/equipas/%s/convites-treinador" % (liga, equipa), {"diasValidade": None})
    cliente = Cliente()
    cliente.pedir("POST", "/api/auth/registo-treinador",
                  {"codigo": convite["codigo"], "nome": nome, "email": "%s-%s@teste.pt" % (nome.lower(), sufixo),
                   "password": "passwordsegura1"})
    return cliente


def correr(ronda):
    sufixo = uuid.uuid4().hex[:8]
    admin = Cliente()
    admin.pedir("POST", "/api/auth/login", {"email": "admin@teste.pt", "password": "passwordsegura1"})
    gestor = conta(admin, sufixo, "Marta")
    estranho = conta(admin, sufixo, "Estranho")

    liga = gestor.pedir("POST", "/api/ligas", {"nome": "Bocas " + sufixo, "maxEquipas": 6})["id"]
    a = gestor.pedir("POST", "/api/ligas/%s/equipas" % liga, {"nome": "Alfa", "treinador": "TA"})["id"]
    b = gestor.pedir("POST", "/api/ligas/%s/equipas" % liga, {"nome": "Beta", "treinador": "TB"})["id"]
    rui = treinador(gestor, liga, a, sufixo, "Rui")
    ana = treinador(gestor, liga, b, sufixo, "Ana")
    # Um treinador de outra liga do mesmo gestor não entra nesta.
    outra = gestor.pedir("POST", "/api/ligas", {"nome": "Outra " + sufixo, "maxEquipas": 6})["id"]
    c = gestor.pedir("POST", "/api/ligas/%s/equipas" % outra, {"nome": "Gama", "treinador": "TC"})["id"]
    vizinho = treinador(gestor, outra, c, sufixo, "Vizinho")

    fechada = gestor.pedir("POST", "/api/ligas/%s/jornadas" % liga)["id"]
    for equipa, pontos in ((a, 9), (b, 4)):
        gestor.pedir("PUT", "/api/ligas/%s/jornadas/%s/resultados" % (liga, fechada), {"equipaId": equipa, "pontuacao": pontos})
    gestor.pedir("POST", "/api/ligas/%s/jornadas/%s/fechar" % (liga, fechada))
    aberta = gestor.pedir("POST", "/api/ligas/%s/jornadas" % liga)["id"]
    conversa = "/api/bocas/%s/jornadas/%s" % (liga, fechada)

    # Quem entra
    for nome, cliente in (("gestor", gestor), ("treinador", rui)):
        st, corpo = cliente.pedir("GET", conversa, bruto=True)
        igual("%s lê a conversa" % nome, st, 200)
    for nome, cliente in (("conta de fora", estranho), ("treinador de outra liga", vizinho), ("sem sessão", Cliente())):
        st, _ = cliente.pedir("GET", conversa, bruto=True)
        verificar("%s não lê (%s)" % (nome, st), st in (401, 404))
        st, _ = cliente.pedir("POST", conversa, {"texto": "olá"}, bruto=True)
        verificar("%s não escreve (%s)" % (nome, st), st in (401, 403, 404))
    st, _ = rui.pedir("POST", "/api/bocas/%s/jornadas/%s" % (liga, aberta), {"texto": "já ganhei"}, bruto=True)
    igual("jornada aberta recusada", st, 409)

    # Escrever, validar
    st, boca = rui.pedir("POST", conversa, {"texto": "  Nove pontos, Ana. Nove.  "}, bruto=True)
    igual("treinador escreve", st, 201)
    igual("texto aparado", boca["texto"], "Nove pontos, Ana. Nove.")
    igual("papel é a equipa", boca["papel"], "Alfa")
    st, _ = rui.pedir("POST", conversa, {"texto": "x" * 281}, bruto=True)
    igual("281 caracteres recusados", st, 400)
    st, _ = rui.pedir("POST", conversa, {"texto": "   "}, bruto=True)
    igual("vazio recusado", st, 400)
    st, resposta = ana.pedir("POST", conversa, {"texto": "<script>alert(1)</script> sorte"}, bruto=True)
    igual("html guarda-se como texto", resposta["texto"], "<script>alert(1)</script> sorte")
    resposta_ana = resposta["id"]

    # Reações
    r = "/api/bocas/%s/bocas/%s/reacoes/" % (liga, boca["id"])
    igual("reage", ana.pedir("PUT", r + "palhaco"), [{"codigo": "palhaco", "total": 1, "minha": True}])
    gestor.pedir("PUT", r + "palhaco")
    igual("desliga a dela", ana.pedir("PUT", r + "palhaco"), [{"codigo": "palhaco", "total": 1, "minha": False}])
    st, _ = ana.pedir("PUT", r + "bomba", bruto=True)
    igual("reação fora do conjunto", st, 400)
    st, _ = estranho.pedir("PUT", r + "riso", bruto=True)
    igual("de fora não reage", st, 404)

    # Apagar
    st, _ = ana.pedir("DELETE", "/api/bocas/%s/bocas/%s" % (liga, boca["id"]), bruto=True)
    igual("não apaga a de outro", st, 400)
    st, _ = vizinho.pedir("DELETE", "/api/bocas/%s/bocas/%s" % (liga, boca["id"]), bruto=True)
    igual("treinador de outra liga não apaga", st, 404)
    st, _ = gestor.pedir("DELETE", "/api/bocas/%s/bocas/%s" % (liga, boca["id"]), bruto=True)
    igual("gestor apaga, com as reações", st, 204)
    st, _ = ana.pedir("DELETE", "/api/bocas/%s/bocas/%s" % (liga, resposta_ana), bruto=True)
    igual("a autora apaga a sua", st, 204)
    igual("conversa vazia", gestor.pedir("GET", conversa)["bocas"], [])

    # O link público não mostra nada disto
    codigo = gestor.pedir("POST", "/api/ligas/%s/link-publico" % liga)["codigo"]
    rui.pedir("POST", conversa, {"texto": "segredo da liga"})
    publico = Cliente()
    st, corpo = publico.pedir("GET", "/api/publico/ligas/%s" % codigo, bruto=True)
    verificar("a liga pública não traz bocas", "segredo da liga" not in str(corpo))

    # Medalhas e frente a frente, pelos três papéis
    igual("medalhas do gestor", len(gestor.pedir("GET", "/api/ligas/%s/equipas/%s/medalhas" % (liga, a))), 9)
    medalhas = rui.pedir("GET", "/api/minhas-ligas/%s/equipas/%s/medalhas" % (liga, b))
    igual("medalhas de outra equipa, pelo treinador", [m["codigo"] for m in medalhas if m["conquistada"]], ["colher"])
    st, _ = estranho.pedir("GET", "/api/minhas-ligas/%s/equipas/%s/medalhas" % (liga, a), bruto=True)
    igual("medalhas de fora", st, 404)
    f = rui.pedir("GET", "/api/minhas-ligas/%s/rivalidade?a=%s&b=%s" % (liga, a, b))
    igual("frente a frente do treinador", (f["vitoriasA"], f["vitoriasB"], f["pontosA"], f["pontosB"]), (1, 0, 9, 4))
    f = publico.pedir("GET", "/api/publico/ligas/%s/rivalidade?a=beta&b=Alfa" % codigo)
    igual("frente a frente público pelo nome", (f["equipaA"], f["vitoriasB"]), ("Beta", 1))
    st, _ = gestor.pedir("GET", "/api/ligas/%s/rivalidade?a=%s&b=%s" % (liga, a, c), bruto=True)
    igual("equipa de outra liga", st, 404)

    # Liga terminada: fica para ler
    gestor.pedir("POST", "/api/ligas/%s/terminar" % liga)
    lida = ana.pedir("GET", conversa)
    igual("terminada: não se escreve", lida["podeEscrever"], False)
    igual("terminada: lê-se", len(lida["bocas"]), 1)
    st, _ = ana.pedir("POST", conversa, {"texto": "e agora?"}, bruto=True)
    igual("terminada: escrever recusado", st, 409)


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
