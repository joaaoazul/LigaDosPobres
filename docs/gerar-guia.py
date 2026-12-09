# -*- coding: utf-8 -*-
"""Gera o guia do programador em PDF: docs/pdf/GUIA_DO_PROGRAMADOR.pdf

    python docs/gerar-guia.py            # --forcar: gera mesmo com texto a transbordar

Precisa so do Python 3 e de um Chrome ou Edge, que imprime em modo headless
(o mesmo que docs/gerar-pdf.py). Noutro browser: NAVEGADOR=/caminho/do/browser.

Ao contrario dos manuais, este guia nao vem de um markdown: sao paginas A4
fixas, desenhadas aqui. Por isso o script:

  * calcula os numeros que envelhecem (migracoes, testes, versao do codigo) a
    partir do repositorio, em vez de os deixar escritos no texto;
  * recusa-se a gerar o PDF se algum texto transbordar a sua pagina. Uma pagina
    fixa corta o que sobra sem avisar, e um guia com a ultima linha cortada e
    pior do que um guia que nao sai.

Para mudar o texto, edita as funcoes pagina_* mais abaixo. Marcas permitidas
no texto: `codigo` e **negrito**.
"""
import datetime
import html
import io
import os
import re
import shutil
import subprocess
import sys
import tempfile
import time

MESES = [u'janeiro', u'fevereiro', u'mar\u00e7o', u'abril', u'maio', u'junho', u'julho',
         u'agosto', u'setembro', u'outubro', u'novembro', u'dezembro']

BROWSERS = [
    r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe',
    r'C:\Program Files\Microsoft\Edge\Application\msedge.exe',
    r'C:\Program Files\Google\Chrome\Application\chrome.exe',
    '/usr/bin/microsoft-edge',
    '/usr/bin/google-chrome',
    '/usr/bin/chromium',
]

# O emblema do Quota, o mesmo de static/icones/quota.svg.
EMBLEMA = (u'<svg viewBox="0 0 512 512" xmlns="http://www.w3.org/2000/svg">'
           u'<rect width="512" height="512" rx="112" fill="#141518"/>'
           u'<circle cx="256" cy="256" r="150" fill="none" stroke="#f0f1f3" '
           u'stroke-width="40" opacity="0.28"/>'
           u'<path d="M256 106a150 150 0 0 1 129.9 75" fill="none" stroke="#ff5a1f" '
           u'stroke-width="40" stroke-linecap="round"/></svg>')

SETA = (u'<svg class="seta" width="22" height="12" viewBox="0 0 22 12"><path d="M1 6h18M15 1.5L19.5 6 '
        u'15 10.5" fill="none" stroke="#B4B6CC" stroke-width="1.7" stroke-linecap="round" '
        u'stroke-linejoin="round"/></svg>')

CSS = u"""
@font-face { font-family:"Outfit"; src:url("FONTDIR/outfit.woff2") format("woff2");
             font-weight:100 900; }
@font-face { font-family:"Outfit"; src:url("FONTDIR/outfit-ext.woff2") format("woff2");
             font-weight:100 900; unicode-range:U+0100-02AF,U+1E00-1EFF,U+20A0-20CF; }
@font-face { font-family:"JetBrains Mono"; src:url("FONTDIR/jetbrains-mono.woff2") format("woff2");
             font-weight:100 800; }

@page { size:210mm 297mm; margin:0; }
:root { --indigo:#5856D6; --teal:#30B0C7; --laranja:#FF9F0A; --marinho:#2D2A8C; --verde:#2FA866;
        --tinta:#14142B; --texto:#2A2A40; --media:#5F6277; --fraca:#9496AA;
        --fundo:#F4F4FA; --regua:#E7E7F0; }
* { box-sizing:border-box; }
html, body { margin:0; padding:0; }
body { font-family:"Outfit",system-ui,sans-serif; color:var(--texto); font-size:12.4px;
       line-height:1.5; -webkit-print-color-adjust:exact; print-color-adjust:exact; }
b { font-weight:650; color:var(--tinta); }
code, .mono { font-family:"JetBrains Mono","DejaVu Sans Mono",monospace; }
code { font-size:.86em; background:#ECECFA; color:#2E2C8A; padding:1px 5px; border-radius:5px;
       white-space:nowrap; }

.pagina { width:210mm; height:297mm; position:relative; overflow:hidden; background:var(--fundo);
          padding:20mm 18mm 0; page-break-after:always; break-after:page; }
.pagina:last-child { page-break-after:auto; break-after:auto; }
.conteudo { height:calc(297mm - 20mm - 24mm); position:relative; }

.cabeca { margin-bottom:16px; }
.selo { display:flex; align-items:center; gap:10px; margin-bottom:14px; }
.selo .n { width:31px; height:31px; border-radius:9px; background:var(--indigo); color:#fff;
           font-weight:700; font-size:16px; display:flex; align-items:center; justify-content:center; }
.selo .r { color:var(--indigo); font-weight:600; font-size:11.5px; letter-spacing:.16em;
           text-transform:uppercase; }
h1.t { font-size:33px; line-height:1.1; letter-spacing:-.025em; margin:0 0 9px; color:var(--tinta);
       font-weight:700; }
.sub { font-size:14.3px; line-height:1.5; color:var(--media); margin:0; max-width:152mm; }
h3 { font-size:16.5px; letter-spacing:-.01em; color:var(--tinta); margin:18px 0 9px; font-weight:650; }

.cartao { background:#fff; border-radius:16px; padding:15px 18px;
          box-shadow:0 1px 2px rgba(20,20,60,.05), 0 5px 16px rgba(20,20,60,.06); }
.cartao h4 { margin:0 0 5px; font-size:14.5px; font-weight:650; color:var(--tinta);
             display:flex; align-items:center; gap:8px; letter-spacing:-.005em; }
.cartao p { margin:0; color:var(--media); font-size:12.1px; line-height:1.5; }
.cartao p + p { margin-top:6px; }
.cartao p b { color:var(--tinta); }
.ponto { width:9px; height:9px; border-radius:3px; flex:none; display:inline-block; }
.c-indigo { background:var(--indigo); } .c-teal { background:var(--teal); }
.c-laranja { background:var(--laranja); } .c-marinho { background:var(--marinho); }
.c-verde { background:var(--verde); }

.grade2 { display:grid; grid-template-columns:minmax(0,1fr) minmax(0,1fr); gap:13px; }
.grade2.larga { grid-template-columns:minmax(0,1.3fr) minmax(0,1fr); }
.grade2.dir { grid-template-columns:minmax(0,1.05fr) minmax(0,1fr); }
.grade3 { display:grid; grid-template-columns:repeat(3,minmax(0,1fr)); gap:13px; }
.chips { display:flex; flex-wrap:wrap; gap:5px; margin-top:9px; }
.chip { background:#ECECFA; color:#34329A; font-size:10.4px; font-weight:600; padding:2px 8px;
        border-radius:7px; font-family:"JetBrains Mono","DejaVu Sans Mono",monospace; font-weight:500; }

table { width:100%; border-collapse:collapse; }
th { text-align:left; font-size:10.2px; letter-spacing:.14em; text-transform:uppercase;
     color:var(--fraca); font-weight:600; padding:0 0 8px; border-bottom:1px solid var(--regua); }
td { padding:6px 0; border-bottom:1px solid #F0F0F6; vertical-align:top; color:var(--media);
     font-size:12px; line-height:1.4; }
tr:last-child td { border-bottom:0; }
td:first-child { color:var(--tinta); font-weight:650; padding-right:12px; }
.nota { font-size:11.4px; color:var(--media); margin-top:9px; line-height:1.45; }
.nota b { color:var(--tinta); }

.tag { display:inline-block; font-size:10px; font-weight:650; padding:1px 8px; border-radius:99px;
       margin-right:4px; white-space:nowrap; }
.t-verde { background:#DDF3E6; color:#1B7A42; } .t-teal { background:#D8F0F5; color:#13738A; }
.t-ambar { background:#FFEBC6; color:#935700; } .t-laranja { background:#FFE5D0; color:#B24A06; }
.t-indigo { background:#E3E2FA; color:#35339A; }

pre { margin:0; font-family:"JetBrains Mono","DejaVu Sans Mono",monospace; font-size:11px;
      line-height:1.62; white-space:pre-wrap; }
.escuro { background:#161629; border-radius:14px; padding:13px 17px; color:#ECECF8; }
.escuro.curto { padding:11px 14px; } .escuro.curto pre { font-size:10px; }
.escuro .c { color:#8C8EAC; } .escuro .s { color:#7FDDEC; } .escuro .k { color:#FFB02E; }
.arvore pre { font-family:"DejaVu Sans Mono","JetBrains Mono",monospace; font-size:10.6px;
              line-height:1.62; white-space:pre; color:#14142B; }
.arvore .d { color:#2E2CB8; font-weight:700; } .arvore .m { color:#8E90A8; }

ul.pontos { margin:6px 0 0; padding-left:18px; } ul.pontos li { margin:4px 0; color:var(--media); font-size:12px; }
ul.pontos li b { color:var(--tinta); }

.cadeia { display:grid; grid-template-columns:1fr 22px 1fr 22px 1fr 22px 1fr; align-items:center; gap:7px; }
.cadeia .cartao { text-align:center; padding:14px 11px; height:100%; }
.cadeia .icone { width:27px; height:27px; border-radius:8px; margin:0 auto 7px; color:#fff;
                 font-size:11px; font-weight:700; display:flex; align-items:center; justify-content:center; }
.cadeia h4 { justify-content:center; display:block; margin:0 0 3px; font-size:13.5px; }
.cadeia p { font-size:10.8px; line-height:1.4; }
.cadeia code { font-size:9.4px; padding:1px 4px; }

.passos { display:flex; flex-direction:column; gap:11px; }
.passo { display:flex; gap:14px; align-items:flex-start; }
.passo .num { width:44px; height:44px; flex:none; border-radius:13px; color:#fff; font-weight:700;
              font-size:18px; display:flex; align-items:center; justify-content:center; }
.passo h4 { margin:0 0 2px; font-size:14.5px; color:var(--tinta); font-weight:650; }
.passo p { margin:0; color:var(--media); font-size:12px; line-height:1.45; }

.frase { background:#fff; border-radius:12px; padding:10px 16px; margin-bottom:8px; font-size:12.4px;
         color:var(--texto); display:flex; gap:14px; box-shadow:0 1px 2px rgba(20,20,60,.04); }
.frase .q { color:var(--indigo); font-weight:700; width:70px; flex:none; }

.lista-itens { display:flex; flex-direction:column; }
.item { display:flex; align-items:baseline; gap:14px; padding:8.5px 0; border-bottom:1px solid var(--regua); }
.item .n { color:var(--indigo); font-weight:700; font-size:14px; width:26px; }
.item .a { font-size:14.5px; color:var(--tinta); flex:1; }
.item .b { color:var(--fraca); font-size:11.4px; }

.caixa { display:flex; gap:9px; align-items:flex-start; padding:3px 0; font-size:12px; color:var(--texto); }
.caixa i { width:15px; height:15px; border:1.5px solid #B7B9D0; border-radius:5px; flex:none; margin-top:2px; }

.rodape { position:absolute; left:18mm; right:18mm; bottom:11mm; display:flex;
          justify-content:space-between; align-items:center; font-size:10.6px; color:var(--fraca); }
.rodape .m { display:flex; align-items:center; gap:7px; font-weight:600; color:var(--media); }
.rodape svg { width:15px; height:15px; border-radius:4px; }

/* capa */
.capa { padding:0; color:#fff; background:
        radial-gradient(130% 85% at 88% 8%, #7272F5 0%, #5352D4 34%, #35339C 68%, #2B2A86 100%); }
.capa .logo { position:absolute; left:20mm; top:25mm; display:flex; align-items:center; gap:14px; }
.capa .logo svg { width:58px; height:58px; border-radius:15px; box-shadow:0 6px 18px rgba(0,0,10,.28); }
.capa .logo span { font-size:35px; font-weight:650; letter-spacing:-.02em; }
.capa .corpo { position:absolute; left:20mm; right:20mm; top:98mm; }
.capa .etq { font-size:12.4px; font-weight:600; letter-spacing:.2em; color:#D5D4FA; margin-bottom:18px; }
.capa h1 { margin:0 0 20px; font-size:61px; line-height:1.0; letter-spacing:-.035em; font-weight:700; }
.capa h1 em { color:#FFA21C; font-style:normal; }
.capa p { margin:0 0 26px; font-size:17px; line-height:1.55; max-width:145mm; color:#E9E8FF; }
.capa .pilulas { display:flex; flex-wrap:wrap; gap:8px; }
.capa .pilulas span { background:rgba(255,255,255,.17); border-radius:99px; padding:5px 13px;
                      font-size:11.6px; font-weight:600; color:#F1F0FF; }
.capa .fim { position:absolute; left:20mm; bottom:19mm; font-size:11.6px; line-height:1.75; color:#E3E2FC; }

.apelo { display:flex; gap:16px; align-items:center; background:var(--indigo); color:#fff;
         border-radius:16px; padding:16px 20px; }
.apelo svg { width:56px; height:56px; border-radius:15px; flex:none; background:rgba(255,255,255,.18);
             padding:0; }
.apelo h4 { margin:0 0 3px; font-size:18px; color:#fff; font-weight:650; }
.apelo p { margin:0; font-size:13.4px; color:#EDEDFF; }
"""

# ---------------------------------------------------------------- utilitarios


def i(texto):
    """Escapa o texto e aplica as duas marcas: `codigo` e **negrito**."""
    t = html.escape(texto, quote=False)
    t = re.sub(r'`([^`]+)`', r'<code>\1</code>', t)
    t = re.sub(r'\*\*([^*]+)\*\*', r'<b>\1</b>', t)
    return t


def pagina(numero, rotulo, titulo, subtitulo, corpo):
    """Uma pagina interior. O numero da secao e o do selo; a pagina vem logo a seguir
    ao indice, por isso o numero impresso no rodape e a secao mais dois."""
    return (u'<section class="pagina"><div class="conteudo">'
            u'<div class="cabeca"><div class="selo"><div class="n">%d</div>'
            u'<div class="r">%s</div></div><h1 class="t">%s</h1>%s</div>%s</div>'
            u'<div class="rodape"><span class="m">%s<span>Quota \u00b7 guia do programador</span></span>'
            u'<span>%d</span></div></section>'
            % (numero, html.escape(rotulo), html.escape(titulo),
               (u'<p class="sub">%s</p>' % i(subtitulo)) if subtitulo else u'',
               corpo, EMBLEMA, numero + 2))


def cartao(titulo, texto, cor='indigo', chips=(), extra=u''):
    paragrafos = texto if isinstance(texto, (list, tuple)) else [texto]
    return (u'<div class="cartao"><h4><span class="ponto c-%s"></span>%s</h4>%s%s%s</div>'
            % (cor, i(titulo), u''.join(u'<p>%s</p>' % i(p) for p in paragrafos),
               (u'<div class="chips">%s</div>' % u''.join(u'<span class="chip">%s</span>' % html.escape(c)
                                                          for c in chips)) if chips else u'',
               extra))


def tabela(cabecalho, linhas, larguras):
    cab = u''.join(u'<th style="width:%s">%s</th>' % (l, html.escape(c)) for c, l in zip(cabecalho, larguras))
    corpo = u''.join(u'<tr>%s</tr>' % u''.join(u'<td>%s</td>' % c for c in linha) for linha in linhas)
    return u'<table><thead><tr>%s</tr></thead><tbody>%s</tbody></table>' % (cab, corpo)


def tag(texto, cor):
    return u'<span class="tag t-%s">%s</span>' % (cor, html.escape(texto))


def realcar(linha):
    """Cor minima para os blocos escuros: comentarios, texto entre aspas e
    meia duzia de palavras de JavaScript."""
    m = re.match(r'^(.*?)(\s*(?:#|//).*)$', linha)
    codigo, comentario = (m.group(1), m.group(2)) if m else (linha, u'')
    codigo = html.escape(codigo, quote=False)
    codigo = re.sub(r'("[^"]*")', r'<span class="s">\1</span>', codigo)
    codigo = re.sub(r'\b(const|await|async|function|return)\b', r'<span class="k">\1</span>', codigo)
    if comentario:
        comentario = u'<span class="c">%s</span>' % html.escape(comentario, quote=False)
    return codigo + comentario


def escuro(linhas, classe=u''):
    return (u'<div class="escuro %s"><pre>%s</pre></div>'
            % (classe, u'\n'.join(realcar(l) for l in linhas)))


def arvore(entradas):
    """Cada entrada: (prefixo, nome, descricao, e_pasta)."""
    linhas = []
    for prefixo, nome, descricao, pasta in entradas:
        cor = u'd' if pasta else u''
        if prefixo.strip()[:1] not in (u'\u251c', u'\u2502', u'\u2514'):
            prefixo = u'<span class="d">%s</span>' % html.escape(prefixo)
        else:
            prefixo = html.escape(prefixo)
        linhas.append(u'%s<span class="%s">%s</span>%s'
                      % (prefixo, cor, html.escape(nome),
                         (u'  <span class="m">%s</span>' % html.escape(descricao)) if descricao else u''))
    return u'<div class="cartao arvore"><pre>%s</pre></div>' % u'\n'.join(linhas)


# ---------------------------------------------------------------------- factos


def factos(raiz):
    migracoes = os.path.join(raiz, 'src', 'main', 'resources', 'db', 'migration')
    numeros = [int(m.group(1)) for m in (re.match(r'V(\d+)__', f) for f in os.listdir(migracoes)) if m]
    testes = 0
    for pasta, _, ficheiros in os.walk(os.path.join(raiz, 'src', 'test')):
        for f in ficheiros:
            if f.endswith('.java'):
                testes += io.open(os.path.join(pasta, f), encoding='utf-8').read().count('@Test')
    try:
        versao = subprocess.check_output(['git', 'rev-parse', '--short=12', 'HEAD'], cwd=raiz,
                                         stderr=subprocess.DEVNULL).decode().strip()
    except (OSError, subprocess.CalledProcessError):
        versao = u'desconhecida'
    hoje = datetime.date.today()
    return {
        'migracoes': len(numeros), 'proxima': max(numeros) + 1,
        'testes': u'mais de %d' % (testes // 10 * 10),
        'versao': versao, 'mes': u'%s de %d' % (MESES[hoje.month - 1], hoje.year),
    }


# ---------------------------------------------------------------------- paginas


def capa(f):
    return (u'<section class="pagina capa"><div class="logo">%s<span>Quota</span></div>'
            u'<div class="corpo"><div class="etq">GUIA DO PROGRAMADOR</div>'
            u'<h1>A app toda,<br>e por onde <em>come\u00e7ar</em>.</h1>'
            u'<p>Como o Quota est\u00e1 feito, como uma funcionalidade passa do c\u00f3digo \u00e0 produ\u00e7\u00e3o, '
            u'e um plano para contribu\u00edres desde a primeira semana.</p>'
            u'<div class="pilulas"><span>Java 21</span><span>Spring Boot 3.5</span><span>PostgreSQL</span>'
            u'<span>Flyway</span><span>HTML + JavaScript</span></div></div>'
            u'<div class="fim">Quota \u00b7 minhaquota.com<br>Vers\u00e3o do c\u00f3digo %s \u00b7 %s</div></section>'
            % (EMBLEMA, f['versao'], f['mes']))


def pagina_indice(f):
    itens = [
        (u'01', u'O que \u00e9 o Quota', u'o produto'),
        (u'02', u'A arquitetura numa p\u00e1gina', u'as pe\u00e7as e como falam'),
        (u'03', u'O servidor por dentro', u'servi\u00e7os e o padr\u00e3o de cada um'),
        (u'04', u'O ecr\u00e3 por dentro', u'p\u00e1ginas, JavaScript e estilos'),
        (u'05', u'Base de dados, testes e CI', u'o que te protege de partir coisas'),
        (u'06', u'Do c\u00f3digo \u00e0 produ\u00e7\u00e3o', u'ramo, PR, master'),
        (u'07', u'Uma funcionalidade de ponta a ponta', u'as bocas, passo a passo'),
        (u'08', u'Por onde come\u00e7ar', u'o teu plano'),
        (u'09', u'O Claude como guia e QA', u'como pedir ajuda'),
        (u'10', u'Gloss\u00e1rio e armadilhas', u'para ter \u00e0 m\u00e3o'),
    ]
    lista = u''.join(u'<div class="item"><span class="n">%s</span><span class="a">%s</span>'
                     u'<span class="b">%s</span></div>' % (n, html.escape(a), html.escape(b))
                     for n, a, b in itens)
    ideias = (u'<h3 style="margin-top:26px">Tr\u00eas ideias que explicam quase tudo</h3><div class="grade3">%s%s%s</div>'
              % (cartao(u'O servidor manda',
                        u'As regras (quem v\u00ea o qu\u00ea, quanto se paga, quem fica em \u00faltimo) vivem no Java. '
                        u'O `app.js` s\u00f3 mostra e pede; at\u00e9 o valor que ele calcula \u00e9 uma pr\u00e9-visualiza\u00e7\u00e3o: '
                        u'a cobran\u00e7a a s\u00e9rio \u00e9 sempre do servidor.', 'indigo'),
                 cartao(u'O Flyway \u00e9 dono do esquema',
                        u'A base de dados s\u00f3 muda por ficheiros `V<n>__...sql`. O Hibernate apenas valida: '
                        u'se uma entidade e uma tabela n\u00e3o baterem certo, a app nem arranca.', 'teal'),
                 cartao(u'Testa-se sem base de dados',
                        u'Cada reposit\u00f3rio tem uma vers\u00e3o em mem\u00f3ria, por isso os testes dos servi\u00e7os correm '
                        u'em segundos. \u00c9 isto que te deixa mexer sem medo.', 'laranja')))
    return pagina(0, u'Antes de come\u00e7ar', u'O que vais encontrar aqui',
                  u'L\u00ea de seguida uma vez. Depois usa-o como mapa: cada cap\u00edtulo diz onde est\u00e1 o c\u00f3digo de que fala.',
                  u'<div class="lista-itens">%s</div>%s' % (lista, ideias))


def pagina_produto(f):
    cartoes = [
        cartao(u'Ligas e equipas',
               u'O gestor cria a liga e inscreve as equipas. Quem desiste fica marcado como **desistente**: '
               u'nada se apaga, para o hist\u00f3rico das provas se manter.',
               'indigo', [u'Liga', u'Equipa']),
        cartao(u'Jornadas e classifica\u00e7\u00e3o',
               u'Lan\u00e7am-se as pontua\u00e7\u00f5es (gravam-se sozinhas) e fecha-se a jornada; os empates '
               u'desfazem-se antes. As primeiras jornadas s\u00e3o de treino.',
               'teal', [u'Jornada', u'ClassificacaoService']),
        cartao(u'D\u00edvidas',
               u'Cada equipa paga um valor pela posi\u00e7\u00e3o em que ficou, por f\u00f3rmula ou por tabela. H\u00e1 cobran\u00e7as '
               u'de \u00e9poca (Inverno e Ver\u00e3o), IBAN e MB Way \u00e0 vista e o \u201cj\u00e1 paguei\u201d.',
               'laranja', [u'Divida', u'RegraDivida', u'DividaService']),
        cartao(u'Treinadores e convites',
               u'O treinador \u00e9 o lugar de uma equipa; a pessoa \u00e9 a conta. O gestor convida por link ou email. '
               u'Ningu\u00e9m se regista sem convite: cada um serve uma vez e pode ter prazo.',
               'marinho', [u'Treinador', u'ConviteTreinadorService']),
        cartao(u'\u00c9poca, medalhas e jantar',
               u'Uma \u00e9poca nova continua a liga. Medalhas, frente a frente e a probabilidade de pagar o jantar '
               u'calculam-se das jornadas fechadas. As bocas s\u00e3o coment\u00e1rios curtos, por jornada.',
               'verde', [u'EpocaService', u'JantarService']),
        cartao(u'\u00c0 volta',
               u'App instal\u00e1vel que abre sem rede (PWA), notifica\u00e7\u00f5es push, emails pelo Resend, link p\u00fablico '
               u'da classifica\u00e7\u00e3o, classifica\u00e7\u00e3o em PNG, app da Play Store e administra\u00e7\u00e3o.',
               'indigo', [u'sw.js', u'push', u'email']),
    ]
    papeis = tabela(
        [u'Papel', u'O que faz na app'],
        [[u'Gestor', i(u'Cria e gere as suas ligas: equipas, jornadas, regra de d\u00edvida e convites. S\u00f3 v\u00ea o que \u00e9 seu.')],
         [u'Treinador', i(u'V\u00ea a sua equipa, a classifica\u00e7\u00e3o e o que deve. Pode ser tamb\u00e9m gestor, com o mesmo login.')],
         [u'Administrador', i(u'Faz o mesmo que o gestor e ainda gere contas, convites e licen\u00e7as, em `/admin.html`.')],
         [u'P\u00fablico', i(u'Quem abre o link da liga (`/l/...`): s\u00f3 l\u00ea a classifica\u00e7\u00e3o, sem conta.')]],
        [u'22%', u'78%'])
    nota = i(u'Os bugs mais perigosos s\u00e3o de **dinheiro** e de **autoriza\u00e7\u00e3o**: cobrar duas vezes, '
             u'ou algu\u00e9m ver o que \u00e9 de outra pessoa. Por isso as consultas j\u00e1 filtram pelo dono.')
    corpo = (u'<div class="grade2">%s</div><h3>Quem usa e o que pode fazer</h3><div class="cartao">%s'
             u'<p class="nota">%s</p></div>' % (u''.join(cartoes), papeis, nota))
    return pagina(1, u'O produto', u'O que \u00e9 o Quota',
                  u'A app de gest\u00e3o de ligas amadoras: o gestor lan\u00e7a as pontua\u00e7\u00f5es, a app trata da classifica\u00e7\u00e3o e '
                  u'de quem deve o qu\u00ea, e cada treinador v\u00ea a sua equipa.', corpo)


def pagina_arquitetura(f):
    cadeia = (u'<div class="cadeia">'
              u'<div class="cartao"><div class="icone" style="background:#1B1B30">PWA</div><h4>Telem\u00f3vel / PC</h4>'
              u'<p>Instala-se como app e abre sem rede</p></div>%s'
              u'<div class="cartao"><div class="icone" style="background:#6B6E80">C</div><h4>Caddy</h4>'
              u'<p>No servidor pr\u00f3prio: HTTPS, atr\u00e1s da Cloudflare</p></div>%s'
              u'<div class="cartao"><div class="icone" style="background:var(--indigo)">App</div><h4>Spring Boot</h4>'
              u'<p>Java 21, um s\u00f3 jar: a API e os ecr\u00e3s</p><code>src/main</code></div>%s'
              u'<div class="cartao"><div class="icone" style="background:var(--marinho)">DB</div><h4>PostgreSQL</h4>'
              u'<p>Esquema pelo Flyway, c\u00f3pias por cron</p></div></div>' % (SETA, SETA, SETA))
    pasta = arvore([
        (u'LigaDosPobres/', u'', u'', True),
        (u'\u251c\u2500 ', u'src/main/java/', u'a app (com/ligarecord)', True),
        (u'\u251c\u2500 ', u'src/main/resources/', u'', True),
        (u'\u2502  \u251c\u2500 ', u'static/', u'os ecr\u00e3s: HTML, JS, CSS', True),
        (u'\u2502  \u2514\u2500 ', u'db/migration/', u'o esquema (Flyway)', True),
        (u'\u251c\u2500 ', u'src/test/java/', u'os testes', True),
        (u'\u251c\u2500 ', u'testes-e2e/', u'guias ponta a ponta', True),
        (u'\u251c\u2500 ', u'docs/', u'manuais, API e este guia', True),
        (u'\u251c\u2500 ', u'scripts/', u'c\u00f3pias e estado', True),
        (u'\u251c\u2500 ', u'android/', u'receita da app da Play Store', True),
        (u'\u251c\u2500 ', u'.github/workflows/', u'testes e uptime', True),
        (u'\u2514\u2500 ', u'Dockerfile, compose*.yml, Caddyfile', u'', False),
    ])
    docs = (u'<div class="cartao"><h4>Documentos que vale a pena ler</h4><ul class="pontos">'
            u'<li><code>docs/DESENVOLVIMENTO.md</code>: as decis\u00f5es e as armadilhas. O mais importante.</li>'
            u'<li><code>docs/API.md</code>: endpoints, erros e quem pode o qu\u00ea</li>'
            u'<li><code>docs/MANUAL.md</code> e <code>MANUAL_TREINADOR.md</code>: o que cada um v\u00ea</li>'
            u'<li><code>README.md</code>: correr, configurar e publicar</li></ul>'
            u'<p class="nota">Alguns pontos dos docs ficaram para tr\u00e1s: o manual t\u00e9cnico diz 224 testes e a sua '
            u'tabela de migra\u00e7\u00f5es p\u00e1ra na V14. Na d\u00favida, o c\u00f3digo \u00e9 que manda.</p></div>')
    ambientes = (u'<h3>Tr\u00eas sitios onde a app corre</h3><div class="grade3">%s%s%s</div>'
                 % (cartao(u'Local',
                           u'No teu PC. O PostgreSQL sobe num contentor (`docker compose`), com dados de teste. '
                           u'Partir aqui n\u00e3o faz mal nenhum.', 'teal'),
                    cartao(u'CI',
                           u'O GitHub Actions corre a cada push no `master` e a cada PR: `mvn test` e a constru\u00e7\u00e3o '
                           u'da imagem Docker. N\u00e3o publica nada.', 'laranja'),
                    cartao(u'Produ\u00e7\u00e3o',
                           u'`minhaquota.com`, com dados reais. **N\u00e3o h\u00e1 QA no meio:** o que entra no `master` '
                           u'\u00e9 o que vai para cima.', 'indigo')))
    return pagina(2, u'Arquitetura', u'A arquitetura numa p\u00e1gina',
                  u'Um **monolito**: uma aplica\u00e7\u00e3o, uma base de dados. A interface \u00e9 HTML e JavaScript simples, '
                  u'servida pelo mesmo jar que a API. Sem passo de build.',
                  u'%s<h3>A pasta do reposit\u00f3rio</h3><div class="grade2">%s%s</div>%s'
                  % (cadeia, pasta, docs, ambientes))


def pagina_servidor(f):
    linhas = [
        [u'`LimiteDeLoginService`', u'Trava quem tenta adivinhar a password', tag(u'f\u00e1cil', 'verde')],
        [u'`MedalhasService` \u00b7 `RivalidadeService`', u'Medalhas e frente a frente, calculados a cada pedido', tag(u'f\u00e1cil', 'verde')],
        [u'`BocasService` \u00b7 `SuporteService`', u'Bocas e rea\u00e7\u00f5es; formul\u00e1rio de contacto', tag(u'f\u00e1cil', 'verde')],
        [u'`EpocaService`', u'Nova \u00e9poca: copia equipas e regra, liga a liga anterior', tag(u'm\u00e9dio', 'teal')],
        [u'`ClassificacaoService`', u'A tabela, o desempate geral e as setas', tag(u'm\u00e9dio', 'teal')],
        [u'`JantarService`', u'A zona do jantar e a probabilidade de a pagar (simula\u00e7\u00e3o)', tag(u'm\u00e9dio', 'teal')],
        [u'`NotificacoesPush` \u00b7 `push/`', u'Web Push feito s\u00f3 com o JDK, sem Firebase', tag(u'm\u00e9dio', 'teal')],
        [u'`ConviteTreinadorService`', u'Emitir, enviar e aceitar convites de treinador', tag(u'm\u00e9dio', 'teal')],
        [u'`RecuperacaoService` \u00b7 `SecurityConfig`', u'Passwords, sess\u00f5es, rotas p\u00fablicas e permiss\u00f5es',
         tag(u'm\u00e9dio', 'teal') + tag(u'sens\u00edvel', 'laranja')],
        [u'`DividaService` \u00b7 `RegraDivida`', u'Blocos, escalas, pagamentos: o dinheiro', tag(u'dif\u00edcil', 'ambar')],
        [u'`JornadaService`', u'Resultados, fecho, desempate e corre\u00e7\u00f5es (750 linhas)', tag(u'o maior', 'ambar')],
    ]
    tab = tabela([u'Servi\u00e7o', u'O que tem', u'Dificuldade'],
                 [[i(a), i(b), c] for a, b, c in linhas], [u'33%', u'49%', u'18%'])
    padrao = arvore([
        (u'web/', u'BocasController.java', u'HTTP, DTOs, quem \u00e9s', False),
        (u'service/', u'BocasService.java', u'as regras e a grava\u00e7\u00e3o', False),
        (u'domain/', u'Boca.java', u'a entidade (JPA)', False),
        (u'repository/', u'BocaRepository.java', u'a interface', False),
        (u'repository/', u'BocaRepositoryImpl.java', u'em mem\u00f3ria', False),
        (u'repository/jpa/', u'RepositoriosJpa.java', u'adaptador JPA', False),
        (u'repository/jpa/', u'BocaJpaRepository.java', u'Spring Data', False),
    ])
    texto = (u'<div class="cartao"><p><b>Um pedido percorre:</b> Controller (traduz o JSON e sabe quem \u00e9s) '
             u'\u2192 Service (decide: \u00e9s dono da liga? a regra deixa?) \u2192 Repository (a consulta j\u00e1 filtra pelo '
             u'dono: `buscarPorIdEGestor`) \u2192 DTO de resposta. Se o recurso \u00e9 de outra pessoa, a resposta \u00e9 '
             u'**404**, nunca 403.</p><p><b>Entre servi\u00e7os</b> fala-se por eventos: ao lan\u00e7ar um bloco publica-se '
             u'`BlocoLancado` e o `NotificacoesPush` ouve-o, depois do commit.</p></div>')
    texto = texto.replace(u'**404**', u'<b>404</b>')
    texto = re.sub(r'`([^`]+)`', r'<code>\1</code>', texto)
    return pagina(3, u'O servidor', u'O servidor por dentro',
                  u'C\u00f3digo em `src/main/java/com/ligarecord/`, por camadas: `web` \u2192 `service` \u2192 `domain` \u2192 `repository`. '
                  u'A l\u00f3gica vive nos servi\u00e7os, e \u00e9 l\u00e1 que se testa.',
                  u'<div class="cartao">%s</div><h3>O padr\u00e3o de cada funcionalidade (exemplo: bocas)</h3>'
                  u'<div class="grade2 larga">%s%s</div>' % (tab, padrao, texto))


def pagina_ecra(f):
    tree = arvore([
        (u'static/', u'', u'', True),
        (u'\u251c\u2500 ', u'index.html + app.js', u'o gestor (3000 linhas)', False),
        (u'\u251c\u2500 ', u'minhas-ligas.*', u'o treinador', False),
        (u'\u251c\u2500 ', u'minhas-dividas.*', u'as d\u00edvidas do treinador', False),
        (u'\u251c\u2500 ', u'equipa.*', u'a p\u00e1gina da equipa', False),
        (u'\u251c\u2500 ', u'admin.*', u'a administra\u00e7\u00e3o', False),
        (u'\u251c\u2500 ', u'login, registo, convite...', u'sem sess\u00e3o', False),
        (u'\u251c\u2500 ', u'conta.*', u'conta e \u201cInstalar o Quota\u201d', False),
        (u'\u251c\u2500 ', u'sw.js, pwa.js, manifest', u'a app instal\u00e1vel', False),
        (u'\u251c\u2500 ', u'styles.css', u'os estilos todos', False),
        (u'\u2514\u2500 ', u'fontes/, icones/', u'da pr\u00f3pria app', True),
        (u'publico/', u'liga.html', u'a p\u00e1gina p\u00fablica /l/...', False),
    ])
    como = (u'<div class="cartao"><h4>Como um ecr\u00e3 obt\u00e9m dados</h4><ul class="pontos" style="list-style:none;padding:0">'
            u'<li><b>1.</b> A p\u00e1gina carrega o seu `.js`. Sem build nem framework: o que escreves \u00e9 o que corre.</li>'
            u'<li><b>2.</b> O c\u00f3digo chama `api(...)`, que junta o token CSRF e volta ao login se a sess\u00e3o acabou.</li>'
            u'<li><b>3.</b> O que vem do servidor passa por `texto()` antes de entrar em HTML.</li>'
            u'<li><b>4.</b> Depois de gravar, chama `recarregar()`: o \u00fanico s\u00edtio que refresca o ecr\u00e3.</li></ul>')
    como = re.sub(r'`([^`]+)`', r'<code>\1</code>', como)
    como += u'<div style="height:9px"></div>' + escuro([
        u'// app.js: o bot\u00e3o de terminar a liga',
        u'await api(',
        u'  `/api/ligas/${estado.ligaId}/terminar`,',
        u'  { method: "POST" });',
        u'await recarregar();',
        u'mostrarAlerta("Liga terminada.", "sucesso");',
    ], u'curto') + u'</div>'
    regras = (u'<h3>Regras da casa no desenho</h3><div class="grade3">%s%s%s</div>'
              % (cartao(u'Portugu\u00eas simples',
                        u'**Texto de gente.** \u201cEcr\u00e3\u201d, \u201ctelem\u00f3vel\u201d, frases curtas, sem jarg\u00e3o t\u00e9cnico '
                        u'no ecr\u00e3. Como se falasses com o gestor da liga.'),
                 cartao(u'Um s\u00f3 acento',
                        u'**O laranja** (`--sinal`) s\u00f3 aparece onde diz alguma coisa: o l\u00edder, o separador ativo, '
                        u'o bot\u00e3o principal, o foco. Os estados t\u00eam cores pr\u00f3prias.', 'laranja'),
                 cartao(u'Telem\u00f3vel primeiro',
                        u'**Ver a 390 px.** A app tem tema escuro e os n\u00fameros v\u00e3o em JetBrains Mono. '
                        u'Mexeste no que o `sw.js` guarda? Sobe a `VERSAO`.', 'teal')))
    regras = regras.replace(u'**Texto de gente.**', u'<b>Texto de gente.</b>').replace(
        u'**O laranja**', u'<b>O laranja</b>').replace(u'**Ver a 390 px.**', u'<b>Ver a 390 px.</b>')
    regras = re.sub(r'`([^`]+)`', r'<code>\1</code>', regras)
    return pagina(4, u'O ecr\u00e3', u'O ecr\u00e3 por dentro',
                  u'HTML e JavaScript simples em `src/main/resources/static/`, instal\u00e1vel no telem\u00f3vel como app (PWA). '
                  u'Tema escuro, um acento laranja e a fonte Outfit.',
                  u'<div class="grade2 dir">%s%s</div>%s' % (tree, como, regras))


def pagina_seguranca(f):
    migracoes = (u'<div class="cartao"><h4><span class="ponto c-marinho"></span>Migra\u00e7\u00f5es (Flyway)</h4>'
                 u'<p>Cada mudan\u00e7a \u00e0 base de dados \u00e9 um ficheiro <code>V&lt;n&gt;__descricao.sql</code> em '
                 u'<code>src/main/resources/db/migration/</code>. J\u00e1 v\u00e3o %d; a pr\u00f3xima \u00e9 a <b>V%d</b>. '
                 u'Correm por ordem quando a app arranca.</p><ul class="pontos">'
                 u'<li><b>Nunca</b> se edita uma migra\u00e7\u00e3o j\u00e1 aplicada: o Flyway guarda o checksum e a app recusa-se a arrancar. Faz-se outra.</li>'
                 u'<li>O Hibernate s\u00f3 valida (<code>ddl-auto=validate</code>): entidade e tabela desencontradas = a app n\u00e3o arranca.</li>'
                 u'<li>As regras importantes ficam tamb\u00e9m na base de dados (<code>check</code>, <code>unique</code>, '
                 u'\u00edndices \u00fanicos parciais): \u00e9 o que trava dois pedidos ao mesmo tempo.</li></ul></div>'
                 % (f['migracoes'], f['proxima']))
    testes = tabela(
        [u'Tipo', u'Onde', u'Para qu\u00ea'],
        [[u'Servi\u00e7o e dom\u00ednio', u'`src/test/.../service`, `.../domain`', u'Regras e contas com reposit\u00f3rios em mem\u00f3ria. R\u00e1pidos, sem base de dados. \u00d3timos para come\u00e7ar.'],
         [u'Arranque', u'`ArranqueTest`', u'Levanta a app a s\u00e9rio com PostgreSQL num contentor. **Precisa de Docker.** Apanha entidade e migra\u00e7\u00e3o desencontradas.'],
         [u'Seguran\u00e7a', u'`ContaAtivaFilterTest`, `CifraWebPushTest`', u'Conta desativada barrada no pedido seguinte; cifra do push contra o exemplo do RFC.'],
         [u'Ponta a ponta', u'`testes-e2e/*.py`', u'Guias que falam HTTP com a app a correr: sess\u00f5es, autoriza\u00e7\u00e3o entre contas, concorr\u00eancia.']],
        [u'15%', u'33%', u'52%'])
    testes = re.sub(r'`([^`]+)`', r'<code>\1</code>', testes).replace(u'**Precisa de Docker.**', u'<b>Precisa de Docker.</b>')
    cartao_testes = (u'<div class="cartao"><h4><span class="ponto c-indigo"></span>Os testes</h4>%s'
                     u'<p class="nota">S\u00e3o %s testes. Sem o `ArranqueTest`, a suite demorou cerca de dois minutos num contentor Linux. '
                     u'Quase n\u00e3o h\u00e1 testes de controller: a l\u00f3gica vive nos servi\u00e7os e \u00e9 l\u00e1 que se testa.</p></div>' % (testes, f['testes']))
    cartao_testes = re.sub(r'`([^`]+)`', r'<code>\1</code>', cartao_testes)
    comandos = (u'<div class="cartao"><h4><span class="ponto c-teal"></span>Os comandos que vais usar</h4><div style="height:7px"></div>%s'
                u'<p class="nota" style="margin-top:8px">Os endpoints est\u00e3o em <code>docs/API.md</code>. N\u00e3o h\u00e1 contrato gerado: '
                u'atualiza-o \u00e0 m\u00e3o. Para uma base descart\u00e1vel, v\u00ea a sec\u00e7\u00e3o 8 do manual t\u00e9cnico.</p></div>'
                % escuro([u'mvn test                              # tudo (precisa de Docker)',
                          u"mvn test -Dtest='!ArranqueTest'       # tudo, sem Docker",
                          u'mvn test -Dtest=BocasServiceTest      # s\u00f3 uma classe',
                          u'mvn spring-boot:run                   # a app em localhost:8080',
                          u'python3 testes-e2e/e2e.py 3           # ponta a ponta: app em :8081 (LEIA-ME)']))
    return pagina(5, u'Rede de seguran\u00e7a', u'Base de dados, testes e CI',
                  u'\u00c9 isto que te deixa mexer sem medo: se partires algo, um teste deve dizer-to antes de chegar aos gestores.',
                  migracoes + u'<div style="height:13px"></div>' + cartao_testes + u'<div style="height:13px"></div>' + comandos)


def pagina_producao(f):
    fluxo = (u'<div class="cadeia">'
             u'<div class="cartao"><div class="icone" style="background:var(--verde)">1</div><h4>funcionalidades/...</h4>'
             u'<p>o teu ramo, a partir do `master`</p></div>%s'
             u'<div class="cartao"><div class="icone" style="background:var(--teal)">2</div><h4>Pull request</h4>'
             u'<p>revis\u00e3o, e o CI corre os testes</p></div>%s'
             u'<div class="cartao"><div class="icone" style="background:var(--laranja)">3</div><h4>master</h4>'
             u'<p>a vers\u00e3o que vai para produ\u00e7\u00e3o</p></div>%s'
             u'<div class="cartao"><div class="icone" style="background:var(--indigo)">4</div><h4>minhaquota.com</h4>'
             u'<p>o deploy, vigiado pelo uptime</p></div></div>' % (SETA, SETA, SETA))
    fluxo = re.sub(r'`([^`]+)`', r'<code>\1</code>', fluxo)
    pc = (u'<div class="cartao"><h4>No teu PC</h4><div style="height:7px"></div>%s</div>'
          % escuro([u'git fetch origin',
                    u'git switch -c funcionalidades/tema origin/master',
                    u'# ... mexes, testas ...',
                    u"mvn test -Dtest='!ArranqueTest'",
                    u'git add -p            # escolhe o que entra',
                    u'git commit -m "Bocas: ..."',
                    u'git push -u origin funcionalidades/tema',
                    u'gh pr create --base master'], u'curto'))
    boas = (u'<div class="cartao"><h4>Boas pr\u00e1ticas</h4><ul class="pontos">'
            u'<li><b>Commits pequenos</b>, cada um com uma ideia e a mensagem em portugu\u00eas.</li>'
            u'<li><b>Um PR por assunto.</b> Fica mais f\u00e1cil de rever e de desfazer.</li>'
            u'<li><b>Docs no mesmo PR.</b> O das bocas mexeu em quatro documentos.</li>'
            u'<li><b>Nunca</b> commits com segredos: <code>.env</code>, certificados, c\u00f3pias da base ou a chave de assinatura do Android.</li></ul></div>')
    depois = (u'<div class="cartao" style="margin-top:13px"><h4><span class="ponto c-laranja"></span>O que acontece depois do merge</h4>'
              u'<p>O manual t\u00e9cnico diz que o `master` faz deploy autom\u00e1tico no Railway. O README descreve tamb\u00e9m um servidor '
              u'pr\u00f3prio (Docker Compose, Caddy e Cloudflare), e os scripts de c\u00f3pias e de estado apontam para ele. '
              u'**Confirma qual dos dois est\u00e1 ativo antes de mexeres no deploy.**</p>'
              u'<p>Depois de cada deploy, confirma nos logs que as migra\u00e7\u00f5es validaram e que n\u00e3o aparece o aviso '
              u'`Sem EMAIL_CHAVE ou EMAIL_REMETENTE`. Antes de uma migra\u00e7\u00e3o em produ\u00e7\u00e3o, faz uma c\u00f3pia e '
              u'verifica que restaura (`scripts/backup-railway.sh --verificar`).</p>'
              u'<p>O `uptime.yml` pede a p\u00e1gina de entrada de `minhaquota.com` de dez em dez minutos, a partir dos '
              u'servidores do GitHub, e falha se ela n\u00e3o responder.</p>'
              u'<p>E nunca ponhas `-Djava.net.preferIPv6Addresses=true` no Dockerfile: j\u00e1 l\u00e1 esteve e os emails de '
              u'recupera\u00e7\u00e3o falhavam todos com `Network is unreachable`.</p></div>')
    depois = depois.replace(u'**Confirma qual dos dois est\u00e1 ativo antes de mexeres no deploy.**',
                            u'<b>Confirma qual dos dois est\u00e1 ativo antes de mexeres no deploy.</b>')
    depois = re.sub(r'`([^`]+)`', r'<code>\1</code>', depois)
    return pagina(6, u'Fluxo de trabalho', u'Do c\u00f3digo \u00e0 produ\u00e7\u00e3o',
                  u'Sempre pela mesma ordem: um ramo teu, um PR, e s\u00f3 depois o `master`. '
                  u'Foi assim que entraram os PRs #6, #7 e #8.',
                  u'%s<div class="grade2 larga" style="margin-top:13px">%s%s</div>%s' % (fluxo, pc, boas, depois))


def pagina_exemplo(f):
    passos = [
        (u'Ler antes de escrever', u'`docs/DESENVOLVIMENTO.md` (sec\u00e7\u00f5es 1 a 4) e um vizinho parecido, como o `MedalhasService`. '
                                   u'Depois um plano curto com as d\u00favidas. S\u00f3 ent\u00e3o se escreve c\u00f3digo.', 'indigo'),
        (u'Migra\u00e7\u00e3o', u'`V30__bocas.sql`: duas tabelas novas com `on delete cascade`, \u00edndices e '
                                u'`unique (boca_id, autor_id, codigo)` para uma rea\u00e7\u00e3o de cada por pessoa. S\u00f3 acrescenta.', 'teal'),
        (u'Entidades e reposit\u00f3rios', u'`Boca` e `ReacaoBoca`; a interface `BocaRepository`, a vers\u00e3o em mem\u00f3ria e o adaptador '
                                           u'JPA em `RepositoriosJpa`. As duas vers\u00f5es t\u00eam de se portar igual.', 'marinho'),
        (u'Servi\u00e7o, com testes', u'`BocasService` decide quem participa na liga (`participa`), os limites do texto e as rea\u00e7\u00f5es. '
                                      u'`BocasServiceTest`: 9 testes, sem base de dados.', 'laranja'),
        (u'Controller', u'`BocasController`: um endere\u00e7o s\u00f3, `/api/bocas/{ligaId}`, para o gestor e para os treinadores.', 'indigo'),
        (u'Ecr\u00e3', u'`bocas.js` (novo), `index.html`, `minhas-ligas.*`, `app.js` e 78 linhas de `styles.css`.', 'teal'),
        (u'Guia e2e, docs, PR', u'`testes-e2e/bocas.py`, mais `API.md`, `DESENVOLVIMENTO.md`, `MANUAL.md` e `MANUAL_TREINADOR.md`. '
                                u'Tudo no PR #6 para o `master`.', 'marinho'),
    ]
    cores = {'indigo': '#5856D6', 'teal': '#30B0C7', 'marinho': '#2D2A8C', 'laranja': '#FF9F0A'}
    html_passos = u''.join(
        u'<div class="passo"><div class="num" style="background:%s">%d</div><div><h4>%s</h4><p>%s</p></div></div>'
        % (cores[c], n, html.escape(t), re.sub(r'`([^`]+)`', r'<code>\1</code>', html.escape(d, quote=False)))
        for n, (t, d, c) in enumerate(passos, 1))
    estudar = (u'<div class="cartao" style="margin-top:14px"><h4>Para estudar: v\u00ea os commits um a um</h4>'
               u'<div style="height:7px"></div>%s'
               u'<p class="nota">As bocas t\u00eam tabelas, servi\u00e7o e ecr\u00e3. O jantar \u00e9 o exemplo oposto: um servi\u00e7o '
               u'de c\u00e1lculo e uma s\u00f3 coluna nova; o resultado calcula-se, n\u00e3o se guarda.</p></div>'
               % escuro([u'git show 43f80cb --stat   # as bocas, por inteiro',
                         u'git show bcce16e --stat   # o jantar: o c\u00e1lculo no servidor',
                         u'git show 65fb3f9 --stat   # o jantar: o ecr\u00e3',
                         u'git log --merges --oneline  # os PRs que entraram']))
    return pagina(7, u'Exemplo real', u'Uma funcionalidade de ponta a ponta',
                  u'As **bocas**, coment\u00e1rios curtos numa jornada fechada, entraram no PR #6 (commit `43f80cb`, 25 ficheiros). '
                  u'\u00c9 a ordem que te aconselho.',
                  u'<div class="passos">%s</div>%s' % (html_passos, estudar))


def pagina_plano(f):
    passos = [
        (u'P\u00f4r a app a correr no teu PC',
         u'JDK 21, Maven e o Docker Desktop ligado. Segue o \u201cCorrer localmente\u201d do README (`.env`, `docker compose up -d`, `mvn spring-boot:run`). '
         u'Objetivo: entrares em `localhost:8080` como administrador, criares uma liga, duas equipas e uma jornada. '
         u'Fazemos juntos na primeira sess\u00e3o.', 'teal'),
        (u'1.\u00ba PR: `.gitattributes`',
         u'O reposit\u00f3rio n\u00e3o tem um. No Windows, o git pode p\u00f4r fins de linha CRLF nos `.sh` (c\u00f3pias, estado) e eles '
         u'partem num servidor Linux. Uma regra `*.sh text eol=lf` resolve. Aprendes o git, os ramos e os PRs sem arriscar a app.', 'indigo'),
        (u'Um teste novo em `EscalaColadaTest`',
         u'Os gestores colam a tabela de valores de uma nota do telem\u00f3vel. Que formas aparecem? Experimenta `1\u00ba - 0,20 \u20ac`: '
         u'escreves o teste, corres, e o que acontecer ensina-te como a regra funciona. Java e JUnit num s\u00edtio simples.', 'laranja'),
        (u'Uma mudan\u00e7a pequena no ecr\u00e3',
         u'Um texto, um aviso, um estado vazio mais simp\u00e1tico. N\u00e3o h\u00e1 build: editas o `.js` ou o `.html` e recarregas. '
         u'Fazes o caminho todo: ramo, PR, e ver a 390 px no telem\u00f3vel.', 'marinho'),
        (u'Uma funcionalidade pequena, de ponta a ponta',
         u'Do tamanho das bocas e longe do dinheiro: migra\u00e7\u00e3o, reposit\u00f3rio (as duas vers\u00f5es), servi\u00e7o, endpoint, teste e ecr\u00e3. '
         u'A receita da p\u00e1gina 9.', 'indigo'),
        (u'S\u00f3 depois: dinheiro e jornadas',
         u'`JornadaService`, `DividaService` e `RegraDivida` t\u00eam dinheiro, concorr\u00eancia e desempates; contas e convites t\u00eam seguran\u00e7a. '
         u'Deixa-os para quando o resto j\u00e1 for f\u00e1cil.', 'teal'),
    ]
    cores = {'indigo': '#5856D6', 'teal': '#30B0C7', 'marinho': '#2D2A8C', 'laranja': '#FF9F0A'}
    html_passos = u''.join(
        u'<div class="passo"><div class="num" style="background:%s">%d</div><div><h4>%s</h4><p>%s</p></div></div>'
        % (cores[c], n, re.sub(r'`([^`]+)`', r'<code>\1</code>', html.escape(t, quote=False)),
           re.sub(r'`([^`]+)`', r'<code>\1</code>', html.escape(d, quote=False)))
        for n, (t, d, c) in enumerate(passos, 1))
    lista = [u'Os testes passam e escreveste pelo menos um novo',
             u'Mudaste a base de dados: migra\u00e7\u00e3o nova (V%d...), s\u00f3 a acrescentar, nunca editar uma antiga' % f['proxima'],
             u'Mudaste um endpoint: `docs/API.md` atualizado',
             u'Mudaste o que o `sw.js` guarda: subiste a `VERSAO`',
             u'Vi o ecr\u00e3 no telem\u00f3vel (390 px)',
             u'O doc do tema est\u00e1 atualizado e n\u00e3o h\u00e1 `.env` nem chaves no commit']
    caixas = u''.join(u'<div class="caixa"><i></i><span>%s</span></div>'
                      % re.sub(r'`([^`]+)`', r'<code>\1</code>', html.escape(t, quote=False)) for t in lista)
    return pagina(8, u'O teu plano', u'Por onde come\u00e7ar',
                  u'Do mais seguro para o mais dif\u00edcil. Cada passo \u00e9 um PR pequeno e real, que entra mesmo na app.',
                  u'<div class="passos">%s</div><div class="cartao" style="margin-top:15px"><h4>Antes de abrir cada PR</h4>'
                  u'<div style="height:5px"></div>%s</div>' % (html_passos, caixas))


def pagina_claude(f):
    frases = [
        (u'Perceber', u'\u201cExplica-me o que acontece quando um gestor fecha uma jornada, desde o bot\u00e3o at\u00e9 \u00e0 base de dados.\u201d'),
        (u'Encontrar', u'\u201cOnde \u00e9 que se decide quem pode ver as d\u00edvidas de uma equipa?\u201d'),
        (u'Planear', u'\u201cQuero acrescentar X. Que ficheiros toco e por que ordem? N\u00e3o escrevas o c\u00f3digo.\u201d'),
        (u'Encalhado', u'\u201cEste teste falha e n\u00e3o percebo porqu\u00ea. D\u00e1-me uma pista, n\u00e3o uma resposta.\u201d'),
        (u'Rever', u'\u201cRev\u00ea o meu ramo funcionalidades/x como se fosses o revisor do PR.\u201d'),
        (u'Testar', u'\u201cCorre os testes do servi\u00e7o de bocas e diz-me o que falhou.\u201d'),
        (u'Aprender', u'\u201cPorque \u00e9 que a jornada guarda uma vers\u00e3o em vez de s\u00f3 verificar o estado antes de fechar?\u201d'),
    ]
    lista = u''.join(u'<div class="frase"><span class="q">%s</span><span>%s</span></div>' % (q, html.escape(t, quote=False))
                     for q, t in frases)
    habitos = (u'<div class="cartao" style="margin-top:14px"><h4>Tr\u00eas h\u00e1bitos que te fazem crescer depressa</h4><ul class="pontos">'
               u'<li><b>Tenta primeiro sozinho uns 20 minutos</b>, depois pergunta. A d\u00favida fica mais concreta e aprendes mais com a resposta.</li>'
               u'<li><b>L\u00ea o diff antes de pedir revis\u00e3o.</b> Metade dos erros v\u00eas tu.</li>'
               u'<li><b>Pergunta \u201cporqu\u00ea\u201d e n\u00e3o s\u00f3 \u201ccomo\u201d.</b> O porqu\u00ea \u00e9 o que te deixa resolver o pr\u00f3ximo problema sozinho.</li></ul>'
               u'<p class="nota">O reposit\u00f3rio n\u00e3o tem um `CLAUDE.md`: o Claude l\u00ea o c\u00f3digo e os docs. '
               u'Se quiseres que siga estas regras sempre, \u00e9 l\u00e1 que se escrevem.</p></div>')
    habitos = re.sub(r'`([^`]+)`', r'<code>\1</code>', habitos)
    topo = (u'<div class="grade2">%s%s</div><h3>Frases que funcionam bem</h3>'
            % (cartao(u'Como guia',
                      u'Pergunta onde e porqu\u00ea. Ele responde com os ficheiros, a ideia e uma pista, n\u00e3o com a solu\u00e7\u00e3o feita.', 'teal'),
               cartao(u'Como QA',
                      u'Quando tiveres algo, pede uma revis\u00e3o. Ele procura bugs, testes em falta e coisas fora do estilo do repo, '
                      u'corre os testes e diz o resultado real.', 'laranja')))
    return pagina(9, u'Trabalhar com o Claude', u'O Claude como guia e QA',
                  u'Quem escreve o c\u00f3digo \u00e9s tu. O Claude explica, aponta o caminho, rev\u00ea e testa. '
                  u'S\u00f3 escreve c\u00f3digo se lho pedires explicitamente.',
                  topo + lista + habitos)


def pagina_glossario(f):
    linhas = [
        [u'`Liga` / \u00e9poca', u'Uma prova. Uma \u00e9poca nova \u00e9 outra liga, ligada \u00e0 anterior.'],
        [u'`Equipa` / desistente', u'Quem entra na liga. Quem sai fica `DESISTENTE`: nada se apaga.'],
        [u'`Gestor` / `Treinador`', u'Gestor \u00e9 a conta (`GESTOR` ou `ADMIN`). Treinador \u00e9 o lugar de uma equipa; a conta liga-se a ele por convite.'],
        [u'`Jornada` TREINO / OFICIAL', u'Uma ronda de pontua\u00e7\u00f5es. Cada tipo numera a partir de 1. Estados: `ABERTA` \u2192 `DESEMPATE` \u2192 `FECHADA`.'],
        [u'`Divida` / bloco / regra', u'A conta de uma equipa. Um bloco \u00e9 uma cobran\u00e7a (inscri\u00e7\u00e3o, per\u00edodo, classifica\u00e7\u00e3o ou acerto); a regra diz quanto se paga por posi\u00e7\u00e3o.'],
        [u'`CobrancaPeriodo`', u'O \u201cInverno\u201d e o \u201cVer\u00e3o\u201d: cobran\u00e7a pela classifica\u00e7\u00e3o geral numa jornada combinada.'],
        [u'jantar', u'Os \u00faltimos 2 ou 3 lugares das equipas ativas; o `JantarService` estima a probabilidade de l\u00e1 acabar.'],
    ]
    tab = tabela([u'No c\u00f3digo', u'Na liga'],
                 [[re.sub(r'`([^`]+)`', r'<code>\1</code>', html.escape(a, quote=False)),
                   re.sub(r'`([^`]+)`', r'<code>\1</code>', html.escape(b, quote=False))] for a, b in linhas],
                 [u'30%', u'70%'])
    armadilhas = [
        (u'Tr\u00eas nomes', u'O produto \u00e9 o **Quota**, o reposit\u00f3rio \u00e9 `LigaDosPobres` e o pacote Java \u00e9 `com.ligarecord`. \u00c9 tudo a mesma coisa.'),
        (u'Migra\u00e7\u00f5es', u'Nunca edites uma `V<n>` j\u00e1 aplicada: o Flyway guarda o checksum e a app recusa-se a arrancar. Faz outra.'),
        (u'Dois reposit\u00f3rios por entidade', u'Uma vers\u00e3o em mem\u00f3ria e outra JPA. T\u00eam de se portar igual, ordena\u00e7\u00e3o inclu\u00edda, ou um teste passa numa ordem que a produ\u00e7\u00e3o n\u00e3o d\u00e1.'),
        (u'Dinheiro', u'Para somar d\u00edvidas usa `listarPorLiga` e soma bloco a bloco. E nunca `setEstado`: o estado da d\u00edvida calcula-se, com `atualizarEstado()`.'),
        (u'Ordem das jornadas', u'`liga.getJornadas()` n\u00e3o vem por ordem cronol\u00f3gica, porque `numJornada` recome\u00e7a em 1 nas oficiais. Usa `Jornada.ORDEM_CRONOLOGICA`.'),
        (u'O ecr\u00e3', u'Escapa sempre o que vem do servidor com `texto()`, e depois de gravar chama `recarregar()`: \u00e9 o \u00fanico s\u00edtio que refresca o ecr\u00e3.'),
    ]
    cartoes = u''.join(
        u'<div class="cartao"><h4><span class="ponto c-laranja"></span>%s</h4><p>%s</p></div>'
        % (html.escape(t), re.sub(r'`([^`]+)`', r'<code>\1</code>',
                                  re.sub(r'\*\*([^*]+)\*\*', r'<b>\1</b>', html.escape(d, quote=False))))
        for t, d in armadilhas)
    apelo = (u'<div class="apelo" style="margin-top:14px">%s<div><h4>Primeiro passo, hoje:</h4>'
             u'<p>abre o Docker Desktop e diz ao Claude \u201cvamos p\u00f4r o Quota a correr no meu PC\u201d.</p></div></div>' % EMBLEMA)
    return pagina(10, u'Para ter \u00e0 m\u00e3o', u'Gloss\u00e1rio e armadilhas', u'',
                  u'<div class="cartao">%s</div><h3>Armadilhas deste reposit\u00f3rio</h3><div class="grade2">%s</div>%s'
                  % (tab, cartoes, apelo))


PAGINAS = [capa, pagina_indice, pagina_produto, pagina_arquitetura, pagina_servidor, pagina_ecra,
           pagina_seguranca, pagina_producao, pagina_exemplo, pagina_plano, pagina_claude, pagina_glossario]

# Marca as paginas cujo conteudo passa da altura disponivel. O browser escreve o
# resultado no atributo data-transborda do <body>, que o script le com --dump-dom.
VERIFICADOR = u"""<script>
window.addEventListener('load', function () {
  var maus = [];
  document.querySelectorAll('.pagina').forEach(function (p, n) {
    var c = p.querySelector('.conteudo');
    if (c && c.scrollHeight > c.clientHeight + 1) { maus.push((n + 1) + ':' + (c.scrollHeight - c.clientHeight) + 'px'); }
  });
  document.body.setAttribute('data-transborda', maus.join(','));
});
</script>"""

# ------------------------------------------------------------------------ main


def procurar_browser():
    do_ambiente = os.environ.get('NAVEGADOR')
    if do_ambiente:
        return do_ambiente
    for caminho in BROWSERS:
        if os.path.exists(caminho):
            return caminho
    return None


def argumentos_base(browser):
    # Como root (contentores), o Chrome so arranca sem sandbox.
    extra = ['--no-sandbox'] if hasattr(os, 'geteuid') and os.geteuid() == 0 else []
    return [browser, '--headless', '--disable-gpu'] + extra


def esperar_por(caminho, segundos=40):
    fim = time.time() + segundos
    while time.time() < fim:
        # Um PDF acabado termina sempre em %%EOF; enquanto o browser esta a
        # escrever, o ficheiro ja existe mas ainda esta a meio.
        try:
            with io.open(caminho, 'rb') as f:
                f.seek(-8, 2)
                if b'%%EOF' in f.read():
                    return True
        except (IOError, OSError, ValueError):
            pass
        time.sleep(0.3)
    return False


def main():
    raiz = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    browser = procurar_browser()
    if browser is None:
        sys.exit(u'Nao encontrei o Chrome nem o Edge. Define NAVEGADOR ou acrescenta o caminho a BROWSERS.')
    fontes = 'file:///' + os.path.join(raiz, 'src', 'main', 'resources', 'static', 'fontes').replace('\\', '/').lstrip('/')
    f = factos(raiz)
    corpo = u''.join(p(f) for p in PAGINAS)
    doc = (u'<!doctype html><html lang="pt"><head><meta charset="utf-8"><title>Quota \u00b7 Guia do programador</title>'
           u'<style>%s</style></head><body>%s%s</body></html>' % (CSS.replace('FONTDIR', fontes), corpo, VERIFICADOR))
    pasta = tempfile.mkdtemp(prefix='guia-quota-')
    origem = os.path.join(pasta, 'guia.html')
    io.open(origem, 'w', encoding='utf-8').write(doc)
    url = 'file:///' + origem.replace('\\', '/').lstrip('/')

    # 1. Os textos cabem nas paginas? Sem isto, o excesso era cortado em silencio.
    dom = subprocess.check_output(argumentos_base(browser) + ['--virtual-time-budget=6000', '--dump-dom', url],
                                  stderr=subprocess.DEVNULL).decode('utf-8', 'replace')
    m = re.search(r'data-transborda="([^"]*)"', dom)
    if m is None:
        sys.exit(u'O browser nao correu o verificador de transbordo. HTML em %s' % origem)
    if m.group(1):
        aviso = u'Texto a mais nestas paginas (pagina:pixeis a mais): %s' % m.group(1)
        if '--forcar' not in sys.argv:
            sys.exit(u'%s\nHTML em %s\nCom --forcar o PDF sai na mesma, com o excesso cortado.' % (aviso, origem))
        print(aviso)

    # 2. Imprimir.
    destino = os.path.join(raiz, 'docs', 'pdf')
    if not os.path.isdir(destino):
        os.makedirs(destino)
    pdf = os.path.join(destino, 'GUIA_DO_PROGRAMADOR.pdf')
    subprocess.check_call(argumentos_base(browser) + ['--no-pdf-header-footer', '--virtual-time-budget=6000',
                                               '--print-to-pdf=' + pdf, url],
                          stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    # O Edge devolve o controlo antes de acabar de escrever o ficheiro, por isso
    # nao basta o processo terminar: e preciso esperar pelo PDF.
    if not esperar_por(pdf):
        sys.exit(u'O browser nao escreveu %s.' % pdf)
    shutil.rmtree(pasta, ignore_errors=True)
    print(u'GUIA_DO_PROGRAMADOR.pdf (%s, %d migracoes, %s testes)' % (f['versao'], f['migracoes'], f['testes']))


if __name__ == '__main__':
    main()
