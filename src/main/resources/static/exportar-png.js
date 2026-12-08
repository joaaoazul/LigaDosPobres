"use strict";

/* Exporta uma tabela de classificação (a geral, ou a de uma jornada) como
   imagem PNG, para mandar para o grupo da liga.

   Desenhada à mão num <canvas>, no browser: sem bibliotecas, sem servidor, e
   sem copiar o ecrã (que trazia botões, cortes e o tamanho do ecrã de quem
   exporta). A imagem tem sempre 1080 de largura, que é o que os telemóveis e
   o WhatsApp mostram sem reduzir, e a altura que as linhas pedirem.

   Partilhado pelas páginas do gestor, do treinador e pela pública: cada uma
   monta o pedido com o que tem e chama exportarClassificacaoPng(). */

const PNG_CORES = {
    fundo: "#141518",
    painel: "#1a1c20",
    regua: "#2b2f35",
    tinta: "#f0f1f3",
    media: "#a0a7b0",
    fraca: "#6e757e",
    sinal: "#ff5a1f",
    ouro: "#e8b931",
    prata: "#c3c8cf",
    bronze: "#c98a52",
    liderFundo: "#1f1c12",
    zona: "#f08a8d",
    zonaFundo: "#1a1517",
    sobe: "#35b36b",
    desce: "#e0484d"
};

const PNG_MEDALHA = { ouro: "ouro", prata: "prata", bronze: "bronze" };
const PNG_BARRA_ZONA = 64;

const PNG_LARGURA = 1080;
const PNG_MARGEM = 64;
const PNG_LINHA = 76;

/* Corta um texto com reticências até caber na largura. */
function pngCaber(ctx, texto, largura) {
    if (ctx.measureText(texto).width <= largura) {
        return texto;
    }
    let corte = texto;
    while (corte.length > 1 && ctx.measureText(corte + "…").width > largura) {
        corte = corte.slice(0, -1);
    }
    return corte + "…";
}

function pngCarregarImagem(url) {
    return new Promise((resolver) => {
        if (!url) {
            resolver(null);
            return;
        }
        const imagem = new Image();
        imagem.onload = () => resolver(imagem);
        // Sem logo, a imagem sai com o emblema: um logo que falha não pode
        // impedir a exportação.
        imagem.onerror = () => resolver(null);
        imagem.src = url;
    });
}

/* O emblema do Quota: o anel com o arco laranja, como no topo da aplicação. */
function pngEmblema(ctx, x, y, raio) {
    ctx.lineWidth = raio * 0.2;
    ctx.strokeStyle = "rgba(240, 241, 243, 0.28)";
    ctx.beginPath();
    ctx.arc(x, y, raio, 0, Math.PI * 2);
    ctx.stroke();
    ctx.strokeStyle = PNG_CORES.sinal;
    ctx.lineCap = "round";
    ctx.beginPath();
    ctx.arc(x, y, raio, -Math.PI / 2, -Math.PI / 6);
    ctx.stroke();
    ctx.lineCap = "butt";
}

/**
 * pedido = {
 *   liga: "Liga do Bairro",
 *   titulo: "Classificação geral" | "Jornada 5",
 *   nota: texto pequeno por baixo do título (opcional),
 *   coluna: "Pts" | "Pontos",
 *   linhas: [{ posicao, equipa, valor, desistente, variacao }],
 *   zonaJantar: 0 | 2 | 3 (só na geral; a barra "Estes pagam o jantar todo"),
 *   logoUrl: endereço do logo da liga, ou null,
 *   ficheiro: nome do ficheiro, sem extensão
 * }
 */
async function exportarClassificacaoPng(pedido) {
    // O tipo de letra da aplicação tem de estar carregado antes de desenhar,
    // ou o canvas cai no do sistema sem dizer nada.
    if (document.fonts) {
        await Promise.all([
            document.fonts.load('700 40px "Outfit"'),
            document.fonts.load('500 30px "Outfit"'),
            document.fonts.load('700 36px "JetBrains Mono"')
        ]).catch(() => null);
    }
    const logo = await pngCarregarImagem(pedido.logoUrl);

    const topo = 200;
    const cabecalhoTabela = 56;
    const rodape = 96;
    // O mesmo pódio e a mesma zona do jantar que o ecrã (classificacao.js).
    const lugares = lugaresDaClassificacao(pedido.linhas, pedido.zonaJantar || 0);
    const comZona = lugares.some((l) => l.inicioZona);
    const altura = topo + cabecalhoTabela + Math.max(pedido.linhas.length, 1) * PNG_LINHA
        + (comZona ? PNG_BARRA_ZONA : 0) + rodape;

    const canvas = document.createElement("canvas");
    canvas.width = PNG_LARGURA;
    canvas.height = altura;
    const ctx = canvas.getContext("2d");
    const letra = (peso, tamanho) => `${peso} ${tamanho}px "Outfit", system-ui, sans-serif`;
    const mono = (peso, tamanho) => `${peso} ${tamanho}px "JetBrains Mono", ui-monospace, monospace`;
    const direita = PNG_LARGURA - PNG_MARGEM;

    ctx.fillStyle = PNG_CORES.fundo;
    ctx.fillRect(0, 0, PNG_LARGURA, altura);

    // Cabeçalho: logo (ou emblema), nome da liga, título e nota.
    const ladoLogo = 88;
    if (logo) {
        const escala = Math.min(ladoLogo / logo.width, ladoLogo / logo.height);
        const w = logo.width * escala;
        const h = logo.height * escala;
        ctx.drawImage(logo, PNG_MARGEM + (ladoLogo - w) / 2, 56 + (ladoLogo - h) / 2, w, h);
    } else {
        pngEmblema(ctx, PNG_MARGEM + ladoLogo / 2, 56 + ladoLogo / 2, 34);
    }
    const xTexto = PNG_MARGEM + ladoLogo + 28;
    const larguraTexto = direita - xTexto;
    ctx.textBaseline = "alphabetic";
    ctx.fillStyle = PNG_CORES.tinta;
    ctx.font = letra(700, 44);
    ctx.fillText(pngCaber(ctx, pedido.liga, larguraTexto), xTexto, 100);
    ctx.fillStyle = PNG_CORES.sinal;
    ctx.font = letra(600, 28);
    ctx.fillText(pngCaber(ctx, pedido.titulo, larguraTexto), xTexto, 140);
    if (pedido.nota) {
        ctx.fillStyle = PNG_CORES.fraca;
        ctx.font = letra(400, 22);
        ctx.fillText(pngCaber(ctx, pedido.nota, larguraTexto), xTexto, 172);
    }

    // Cabeçalho da tabela.
    const xPos = PNG_MARGEM + 20;
    const xEquipa = PNG_MARGEM + 120;
    let y = topo;
    ctx.fillStyle = PNG_CORES.fraca;
    ctx.font = letra(600, 22);
    ctx.fillText("#", xPos, y + 34);
    ctx.fillText("Equipa", xEquipa, y + 34);
    ctx.textAlign = "right";
    ctx.fillText(pedido.coluna, direita - 20, y + 34);
    ctx.textAlign = "left";
    y += cabecalhoTabela;
    ctx.fillStyle = PNG_CORES.regua;
    ctx.fillRect(PNG_MARGEM, y - 2, direita - PNG_MARGEM, 2);

    if (!pedido.linhas.length) {
        ctx.fillStyle = PNG_CORES.media;
        ctx.font = letra(400, 26);
        ctx.fillText("Sem resultados.", xEquipa, y + 48);
    }

    pedido.linhas.forEach((linha, i) => {
        const { lugar, medalha, naZona, inicioZona } = lugares[i];
        const lider = lugar === 0;

        if (inicioZona) {
            pngBarraZona(ctx, y, direita, letra);
            y += PNG_BARRA_ZONA;
        }
        if (lider) {
            ctx.fillStyle = PNG_CORES.liderFundo;
            ctx.fillRect(PNG_MARGEM, y, direita - PNG_MARGEM, PNG_LINHA);
        } else if (naZona) {
            ctx.fillStyle = PNG_CORES.zonaFundo;
            ctx.fillRect(PNG_MARGEM, y, direita - PNG_MARGEM, PNG_LINHA);
        } else if (i % 2 === 1) {
            ctx.fillStyle = PNG_CORES.painel;
            ctx.fillRect(PNG_MARGEM, y, direita - PNG_MARGEM, PNG_LINHA);
        }
        const meio = y + PNG_LINHA / 2;
        const base = meio + 11;
        ctx.globalAlpha = linha.desistente ? 0.45 : 1;

        // A posição num quadrado: ouro, prata e bronze no pódio, como no ecrã.
        const lado = lider ? 50 : 44;
        const xQuadrado = xPos - 6;
        if (PNG_MEDALHA[medalha]) {
            ctx.fillStyle = PNG_CORES[medalha];
            pngRetangulo(ctx, xQuadrado, meio - lado / 2, lado, lado, 8);
            ctx.fill();
            ctx.fillStyle = PNG_CORES.fundo;
        } else {
            ctx.strokeStyle = PNG_CORES.regua;
            ctx.lineWidth = 2;
            pngRetangulo(ctx, xQuadrado + 1, meio - lado / 2 + 1, lado - 2, lado - 2, 8);
            ctx.stroke();
            ctx.fillStyle = PNG_CORES.media;
        }
        ctx.font = mono(700, lider ? 26 : 22);
        ctx.textAlign = "center";
        ctx.fillText(String(linha.posicao), xQuadrado + lado / 2, meio + (lider ? 9 : 8));
        ctx.textAlign = "left";

        // A seta de quem subiu ou desceu na última jornada fechada.
        if (linha.variacao) {
            const sobe = linha.variacao > 0;
            ctx.fillStyle = sobe ? PNG_CORES.sobe : PNG_CORES.desce;
            ctx.font = mono(700, 18);
            ctx.fillText(`${sobe ? "▲" : "▼"}${Math.abs(linha.variacao)}`, xQuadrado + lado + 6, meio + 7);
        }

        const valor = String(linha.valor);
        ctx.font = mono(700, lider ? 40 : 34);
        const larguraValor = ctx.measureText(valor).width;
        ctx.fillStyle = PNG_CORES.tinta;
        ctx.font = letra(lider ? 700 : 600, lider ? 32 : 30);
        const nome = linha.desistente ? `${linha.equipa} (desistiu)` : linha.equipa;
        ctx.fillText(pngCaber(ctx, nome, direita - 20 - larguraValor - 32 - xEquipa), xEquipa, base);

        ctx.fillStyle = lider ? PNG_CORES.ouro : PNG_CORES.tinta;
        ctx.font = mono(700, lider ? 40 : 34);
        ctx.textAlign = "right";
        ctx.fillText(valor, direita - 20, base + 2);
        ctx.textAlign = "left";
        ctx.globalAlpha = 1;

        y += PNG_LINHA;
        ctx.fillStyle = PNG_CORES.regua;
        ctx.fillRect(PNG_MARGEM, y - 1, direita - PNG_MARGEM, 1);
    });

    // Rodapé: a marca e a data, para a imagem não se confundir com uma antiga.
    const data = new Date().toLocaleDateString("pt-PT", { day: "numeric", month: "long", year: "numeric" });
    ctx.fillStyle = PNG_CORES.fraca;
    ctx.font = letra(500, 20);
    ctx.fillText(`Quota · ${data}`, PNG_MARGEM, altura - 44);

    const blob = await new Promise((resolver) => canvas.toBlob(resolver, "image/png"));
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = `${pngNomeFicheiro(pedido.ficheiro)}.png`;
    document.body.appendChild(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(url), 10000);
    return blob;
}

function pngRetangulo(ctx, x, y, w, h, raio) {
    ctx.beginPath();
    ctx.moveTo(x + raio, y);
    ctx.arcTo(x + w, y, x + w, y + h, raio);
    ctx.arcTo(x + w, y + h, x, y + h, raio);
    ctx.arcTo(x, y + h, x, y, raio);
    ctx.arcTo(x, y, x + w, y, raio);
    ctx.closePath();
}

/* A barra da zona do jantar, como no ecrã: régua, seta, o texto, seta, régua. */
function pngBarraZona(ctx, y, direita, letra) {
    const meio = y + PNG_BARRA_ZONA / 2;
    const textoZona = "Estes pagam o jantar todo";
    ctx.font = letra(700, 24);
    const larguraTexto = ctx.measureText(textoZona).width;
    const centro = (PNG_MARGEM + direita) / 2;
    const seta = (x) => {
        ctx.strokeStyle = PNG_CORES.zona;
        ctx.lineWidth = 3;
        ctx.lineCap = "round";
        ctx.lineJoin = "round";
        ctx.beginPath();
        ctx.moveTo(x, meio - 11);
        ctx.lineTo(x, meio + 11);
        ctx.moveTo(x - 7, meio + 4);
        ctx.lineTo(x, meio + 11);
        ctx.lineTo(x + 7, meio + 4);
        ctx.stroke();
        ctx.lineCap = "butt";
    };
    const xSetaEsq = centro - larguraTexto / 2 - 26;
    const xSetaDir = centro + larguraTexto / 2 + 26;
    ctx.fillStyle = PNG_CORES.zona;
    ctx.fillRect(PNG_MARGEM, meio - 1, xSetaEsq - 22 - PNG_MARGEM, 2);
    ctx.fillRect(xSetaDir + 22, meio - 1, direita - xSetaDir - 22, 2);
    seta(xSetaEsq);
    seta(xSetaDir);
    ctx.textAlign = "center";
    ctx.fillText(textoZona, centro, meio + 8);
    ctx.textAlign = "left";
}

/* "Liga do Bairro – Jornada 5" -> "liga-do-bairro-jornada-5". Sem acentos nem
   símbolos, porque há telemóveis que se engasgam com eles num nome de ficheiro. */
function pngNomeFicheiro(texto) {
    return (texto || "classificacao")
        .normalize("NFD").replace(/[̀-ͯ]/g, "")
        .toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-+|-+$/g, "")
        .slice(0, 80) || "classificacao";
}

/* A classificação geral, a partir do que qualquer das três páginas tem: as
   linhas do gestor e do treinador trazem estado "DESISTENTE", as da página
   pública trazem desistente: true. As jornadas servem para a nota: com uma
   jornada ainda aberta, os pontos dela já estão na tabela do gestor, e a
   imagem tem de o dizer. */
function exportarGeralPng(nomeLiga, classificacao, jornadas, logoUrl, zonaJantar) {
    const fechadas = jornadas.filter((j) => !j.estado || j.estado === "FECHADA");
    const aberta = jornadas.find((j) => j.estado && j.estado !== "FECHADA");
    const nota = aberta
        ? `Inclui a jornada ${aberta.numero}, ainda aberta`
        : (fechadas.length
            ? `Depois de ${fechadas.length} ${fechadas.length === 1 ? "jornada" : "jornadas"}`
            : "Ainda sem jornadas");
    return exportarClassificacaoPng({
        liga: nomeLiga,
        titulo: "Classificação geral",
        nota,
        coluna: "Pts",
        linhas: classificacao.map((l) => ({
            posicao: l.posicao,
            equipa: l.equipa,
            valor: l.pontos,
            desistente: Boolean(l.desistente) || l.estado === "DESISTENTE",
            variacao: l.variacao
        })),
        zonaJantar: zonaJantar || 0,
        logoUrl,
        ficheiro: `${nomeLiga} classificacao`
    });
}

/* Os resultados de uma jornada, ordenados pela posição (ou pelos pontos,
   numa jornada aberta, que ainda não tem posições). */
function exportarJornadaPng(nomeLiga, jornada, logoUrl) {
    const resultados = jornada.resultados.slice().sort((a, b) =>
        (a.posicao && b.posicao ? a.posicao - b.posicao : b.pontuacao - a.pontuacao)
        || a.equipa.localeCompare(b.equipa, "pt"));
    const aberta = jornada.estado && jornada.estado !== "FECHADA";
    return exportarClassificacaoPng({
        liga: nomeLiga,
        titulo: `Jornada ${jornada.numero}${jornada.treino ? " (treino)" : ""}`,
        nota: aberta ? "Jornada ainda aberta: resultados por confirmar" : (jornada.corrigida || jornada.corrigidaEm
            ? "Resultados corrigidos pelo gestor" : ""),
        coluna: "Pontos",
        linhas: resultados.map((r, i) => ({
            posicao: r.posicao || i + 1,
            equipa: r.equipa,
            valor: r.pontuacao,
            desistente: false
        })),
        logoUrl,
        ficheiro: `${nomeLiga} jornada ${jornada.numero}`
    });
}

/* O convite do jantar: "Este jantar é oferecido por" e as equipas da zona em
   grande, com o pódio por baixo a agradecer. Para o grupo da liga, a meio da
   época ("se acabasse hoje") ou no fim (o veredicto).

   Recebe as linhas da classificação como cada página as tem (as mesmas da
   tabela e do exportarGeralPng) e as jornadas que faltam, se se souberem
   (ver JantarService): 0 é época acabada, null é não se sabe. */
async function exportarConvitePng(nomeLiga, classificacao, zonaJantar, logoUrl, faltam) {
    if (document.fonts) {
        await Promise.all([
            document.fonts.load('700 64px "Outfit"'),
            document.fonts.load('500 30px "Outfit"'),
            document.fonts.load('700 30px "JetBrains Mono"')
        ]).catch(() => null);
    }
    const logo = await pngCarregarImagem(logoUrl);
    const lugares = lugaresDaClassificacao(classificacao, zonaJantar || 0);
    const pagam = classificacao.filter((_, i) => lugares[i].naZona);
    const podio = classificacao.filter((_, i) => lugares[i].medalha);
    if (!pagam.length) {
        throw new Error("Sem zona do jantar nesta liga.");
    }

    const largura = PNG_LARGURA;
    const altura = 1350;
    const canvas = document.createElement("canvas");
    canvas.width = largura;
    canvas.height = altura;
    const ctx = canvas.getContext("2d");
    const letra = (peso, tamanho) => `${peso} ${tamanho}px "Outfit", system-ui, sans-serif`;
    const mono = (peso, tamanho) => `${peso} ${tamanho}px "JetBrains Mono", ui-monospace, monospace`;
    const centro = largura / 2;
    const util = largura - 2 * PNG_MARGEM;

    ctx.fillStyle = PNG_CORES.fundo;
    ctx.fillRect(0, 0, largura, altura);
    // Uma moldura fina, de menu de restaurante.
    ctx.strokeStyle = PNG_CORES.regua;
    ctx.lineWidth = 2;
    pngRetangulo(ctx, 32, 32, largura - 64, altura - 64, 14);
    ctx.stroke();

    // A liga, em cima e ao centro.
    let y = 96;
    const ladoLogo = 72;
    if (logo) {
        const escala = Math.min(ladoLogo / logo.width, ladoLogo / logo.height);
        ctx.drawImage(logo, centro - logo.width * escala / 2, y, logo.width * escala, logo.height * escala);
    } else {
        pngEmblema(ctx, centro, y + ladoLogo / 2, 28);
    }
    y += ladoLogo + 52;
    ctx.textAlign = "center";
    ctx.textBaseline = "alphabetic";
    ctx.fillStyle = PNG_CORES.media;
    ctx.font = letra(600, 30);
    ctx.fillText(pngCaber(ctx, nomeLiga, util), centro, y);

    // O prato e os talheres.
    y += 70;
    const prato = y + 70;
    ctx.strokeStyle = PNG_CORES.sinal;
    ctx.lineWidth = 5;
    ctx.beginPath();
    ctx.arc(centro, prato, 62, 0, Math.PI * 2);
    ctx.stroke();
    ctx.lineWidth = 3;
    ctx.beginPath();
    ctx.arc(centro, prato, 42, 0, Math.PI * 2);
    ctx.stroke();
    ctx.lineWidth = 5;
    ctx.lineCap = "round";
    ctx.beginPath();
    // garfo
    ctx.moveTo(centro - 100, prato - 50); ctx.lineTo(centro - 100, prato + 60);
    for (const dx of [-12, 0, 12]) {
        ctx.moveTo(centro - 100 + dx, prato - 60); ctx.lineTo(centro - 100 + dx, prato - 30);
    }
    ctx.moveTo(centro - 112, prato - 30); ctx.lineTo(centro - 88, prato - 30);
    // faca
    ctx.moveTo(centro + 100, prato - 60); ctx.lineTo(centro + 100, prato + 60);
    ctx.moveTo(centro + 100, prato - 60); ctx.quadraticCurveTo(centro + 118, prato - 30, centro + 100, prato);
    ctx.stroke();
    ctx.lineCap = "butt";

    // O título.
    y = prato + 140;
    ctx.fillStyle = PNG_CORES.sinal;
    ctx.font = letra(700, 26);
    ctx.fillText("CONVITE", centro, y);
    y += 62;
    ctx.fillStyle = PNG_CORES.tinta;
    ctx.font = letra(700, 50);
    ctx.fillText("Este jantar é oferecido por", centro, y);

    // Quem paga, em grande.
    y += 40;
    const tamanhoNome = pagam.length > 2 ? 64 : 72;
    for (const linha of pagam) {
        y += tamanhoNome + 26;
        ctx.fillStyle = PNG_CORES.zona;
        ctx.font = letra(700, tamanhoNome);
        ctx.fillText(pngCaber(ctx, linha.equipa, util - 40), centro, y);
    }

    // A nota: se a época acabou ou se é "se acabasse hoje".
    y += 64;
    ctx.fillStyle = PNG_CORES.fraca;
    ctx.font = letra(500, 26);
    const nota = faltam === 0 ? "Época acabada. Bom apetite."
        : faltam ? `Se a época acabasse hoje · faltam ${faltam === 1 ? "1 jornada" : `${faltam} jornadas`}`
            : "Se a época acabasse hoje";
    ctx.fillText(nota, centro, y);

    // O pódio, a agradecer.
    y += 92;
    ctx.fillStyle = PNG_CORES.media;
    ctx.font = letra(600, 24);
    ctx.fillText("Com os agradecimentos de", centro, y);
    y += 30;
    const coluna = util / Math.max(podio.length, 1);
    podio.forEach((linha, i) => {
        const x = PNG_MARGEM + coluna * i + coluna / 2;
        const medalha = lugares[classificacao.indexOf(linha)].medalha;
        ctx.fillStyle = PNG_CORES[medalha] || PNG_CORES.media;
        pngRetangulo(ctx, x - 24, y + 10, 48, 48, 8);
        ctx.fill();
        ctx.fillStyle = PNG_CORES.fundo;
        ctx.font = mono(700, 24);
        ctx.fillText(String(i + 1), x, y + 43);
        ctx.fillStyle = PNG_CORES.tinta;
        ctx.font = letra(600, 28);
        ctx.fillText(pngCaber(ctx, linha.equipa, coluna - 24), x, y + 100);
    });

    // Rodapé.
    const data = new Date().toLocaleDateString("pt-PT", { day: "numeric", month: "long", year: "numeric" });
    ctx.fillStyle = PNG_CORES.fraca;
    ctx.font = letra(500, 20);
    ctx.fillText(`Quota · ${data}`, centro, altura - 64);
    ctx.textAlign = "left";

    const blob = await new Promise((resolver) => canvas.toBlob(resolver, "image/png"));
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = `${pngNomeFicheiro(`${nomeLiga} convite jantar`)}.png`;
    document.body.appendChild(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(url), 10000);
    return blob;
}
