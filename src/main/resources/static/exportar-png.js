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
    sinalFundo: "#2a1409"
};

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
 *   linhas: [{ posicao, equipa, valor, desistente }],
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
            document.fonts.load('500 30px "Outfit"')
        ]).catch(() => null);
    }
    const logo = await pngCarregarImagem(pedido.logoUrl);

    const topo = 200;
    const cabecalhoTabela = 56;
    const rodape = 96;
    const altura = topo + cabecalhoTabela + Math.max(pedido.linhas.length, 1) * PNG_LINHA + rodape;

    const canvas = document.createElement("canvas");
    canvas.width = PNG_LARGURA;
    canvas.height = altura;
    const ctx = canvas.getContext("2d");
    const letra = (peso, tamanho) => `${peso} ${tamanho}px "Outfit", system-ui, sans-serif`;
    const direita = PNG_LARGURA - PNG_MARGEM;

    ctx.fillStyle = PNG_CORES.fundo;
    ctx.fillRect(0, 0, PNG_LARGURA, altura);
    ctx.fillStyle = PNG_CORES.sinal;
    ctx.fillRect(0, 0, PNG_LARGURA, 6);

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
    ctx.fillText(pngCaber(ctx, pedido.liga.toUpperCase(), larguraTexto), xTexto, 100);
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
    ctx.font = letra(700, 20);
    ctx.fillText("POS", xPos, y + 34);
    ctx.fillText("EQUIPA", xEquipa, y + 34);
    ctx.textAlign = "right";
    ctx.fillText(pedido.coluna.toUpperCase(), direita - 20, y + 34);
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
        const lider = linha.posicao === 1 && !linha.desistente;
        if (lider) {
            const gradiente = ctx.createLinearGradient(PNG_MARGEM, 0, direita, 0);
            gradiente.addColorStop(0, PNG_CORES.sinalFundo);
            gradiente.addColorStop(0.6, PNG_CORES.fundo);
            ctx.fillStyle = gradiente;
            ctx.fillRect(PNG_MARGEM, y, direita - PNG_MARGEM, PNG_LINHA);
            ctx.fillStyle = PNG_CORES.sinal;
            ctx.fillRect(PNG_MARGEM, y, 4, PNG_LINHA);
        } else if (i % 2 === 1) {
            ctx.fillStyle = PNG_CORES.painel;
            ctx.fillRect(PNG_MARGEM, y, direita - PNG_MARGEM, PNG_LINHA);
        }
        const base = y + PNG_LINHA / 2 + 12;
        ctx.globalAlpha = linha.desistente ? 0.45 : 1;

        ctx.fillStyle = lider ? PNG_CORES.sinal : (linha.posicao <= 3 ? PNG_CORES.tinta : PNG_CORES.fraca);
        ctx.font = letra(700, 36);
        ctx.fillText(String(linha.posicao), xPos, base + 2);

        const valor = String(linha.valor);
        ctx.font = letra(700, 36);
        const larguraValor = ctx.measureText(valor).width;
        ctx.fillStyle = PNG_CORES.tinta;
        ctx.font = letra(600, 30);
        const nome = linha.desistente ? `${linha.equipa} (desistiu)` : linha.equipa;
        ctx.fillText(pngCaber(ctx, nome, direita - 20 - larguraValor - 32 - xEquipa), xEquipa, base);

        ctx.font = letra(700, 36);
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
    ctx.fillText(`QUOTA · ${data}`, PNG_MARGEM, altura - 44);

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
function exportarGeralPng(nomeLiga, classificacao, jornadas, logoUrl) {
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
            desistente: Boolean(l.desistente) || l.estado === "DESISTENTE"
        })),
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
