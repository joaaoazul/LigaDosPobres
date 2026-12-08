"use strict";

/* A tabela da classificação geral, igual nas três páginas que a mostram: a do
   gestor, a do treinador e a do link público. Cada uma passa as linhas que
   tem e diz o que quer à volta (treinadores, a sua equipa realçada).

   Também usada pelo exportar-png.js, para a imagem ter o mesmo pódio e a
   mesma zona do jantar que o ecrã.

   As linhas podem vir do gestor e do treinador (estado: "DESISTENTE",
   equipaId, treinador) ou da página pública (desistente: true, sem ids nem
   treinadores). Daí o classDesistente() e o uso do índice quando não há id. */

const CLS_MEDALHAS = ["ouro", "prata", "bronze"];

const CLS_SETA_ZONA = '<svg class="seta-zona" viewBox="0 0 24 24" aria-hidden="true" focusable="false">'
    + '<path d="M12 4v16M6 14l6 6 6-6"/></svg>';

function clsTexto(valor) {
    const div = document.createElement("div");
    div.textContent = valor == null ? "" : String(valor);
    return div.innerHTML;
}

/* "5.º" com o ".º" na letra do texto: a JetBrains Mono (dos números) não tem
   o º, e o browser ia buscá-lo a outra letra, desalinhado. */
function ordinal(n) {
    return `${n}<span class="ordinal">.º</span>`;
}

function clsDesistente(linha) {
    return Boolean(linha.desistente) || linha.estado === "DESISTENTE";
}

/* Quantas equipas ficam por baixo da barra do jantar. Só aparece quando há
   equipas que cheguem para o pódio e para a zona sem se tocarem: com 5
   equipas e 3 no jantar, o bronze já estava a pagar. */
function tamanhoZonaJantar(zonaDaLiga, equipasAtivas) {
    return zonaDaLiga && equipasAtivas >= zonaDaLiga + 3 ? zonaDaLiga : 0;
}

/* Para cada linha: o lugar entre as ativas (0 = líder, -1 = desistente) e se
   está na zona do jantar. Partilhado com a imagem PNG. */
function lugaresDaClassificacao(linhas, zonaDaLiga) {
    const ativas = linhas.filter((linha) => !clsDesistente(linha));
    const zona = tamanhoZonaJantar(zonaDaLiga, ativas.length);
    return linhas.map((linha) => {
        const lugar = clsDesistente(linha) ? -1 : ativas.indexOf(linha);
        return {
            lugar,
            medalha: CLS_MEDALHAS[lugar] || "",
            naZona: lugar >= 0 && zona > 0 && lugar >= ativas.length - zona,
            inicioZona: lugar >= 0 && zona > 0 && lugar === ativas.length - zona
        };
    });
}

/* A seta ao lado da posição: quantos lugares a equipa ganhou ou perdeu com a
   última jornada fechada. Nada quando ficou igual ou não se sabe. */
function setaMovimento(variacao) {
    if (!variacao) {
        return "";
    }
    const sobe = variacao > 0;
    const n = Math.abs(variacao);
    const titulo = `${sobe ? "Subiu" : "Desceu"} ${n} ${n === 1 ? "lugar" : "lugares"} na última jornada`;
    return `<span class="movimento ${sobe ? "sobe" : "desce"}" title="${titulo}">${sobe ? "&#9650;" : "&#9660;"}${n}</span>`;
}

/**
 * opcoes = {
 *   zonaJantar: 0 | 2 | 3,
 *   comTreinador: mostra o treinador por baixo do nome,
 *   minhas: ids das equipas a realçar (a do treinador que vê),
 *   badgeDesistente: (linha) => HTML da etiqueta de quem desistiu,
 *   ligarEquipa: (linha) => endereço das estatísticas da equipa, ou nada
 * }
 */
function tabelaClassificacao(linhas, opcoes) {
    const o = opcoes || {};
    const minhas = new Set(o.minhas || []);
    const lugares = lugaresDaClassificacao(linhas, o.zonaJantar);
    const ativas = linhas.filter((linha) => !clsDesistente(linha));
    const pontosLider = ativas.length ? ativas[0].pontos : 0;
    const etiqueta = o.badgeDesistente || (() => `<span class="badge vermelho">Desistente</span>`);

    const corpo = linhas.map((linha, i) => {
        const { lugar, medalha, naZona, inicioZona } = lugares[i];
        const desistente = lugar < 0;
        const minha = linha.equipaId && minhas.has(linha.equipaId);
        const classes = [
            lugar === 0 ? "lider" : "",
            desistente ? "linha-desistente" : "",
            naZona ? "na-zona" : "",
            minha ? "minha-equipa" : ""
        ].filter(Boolean).join(" ");
        const barra = !inicioZona ? "" : `
            <tr class="linha-zona">
                <td colspan="5">
                    <div class="zona-jantar">
                        <span class="regua-zona"></span>${CLS_SETA_ZONA}<span>Estes pagam o jantar todo</span>${CLS_SETA_ZONA}<span class="regua-zona"></span>
                    </div>
                </td>
            </tr>`;
        return `${barra}
            <tr class="${classes}"${minha ? ' aria-current="true"' : ""}>
                <td class="col-pos"><span class="pos ${medalha}">${linha.posicao}</span>${setaMovimento(linha.variacao)}</td>
                <td class="col-equipa">
                    <span class="equipa">${o.ligarEquipa && linha.equipaId
                        ? `<a class="ligacao-equipa" href="${o.ligarEquipa(linha)}">${clsTexto(linha.equipa)}</a>`
                        : clsTexto(linha.equipa)}${minha ? ' <span class="a-tua">a tua</span>' : ""}</span>
                    ${o.comTreinador && linha.treinador ? `<span class="treinador">${clsTexto(linha.treinador)}</span>` : ""}
                    ${desistente ? etiqueta(linha) : ""}
                </td>
                <td class="col-ultima numero">${linha.ultima == null ? "&ndash;" : linha.ultima}</td>
                <td class="col-atras numero">${desistente || lugar === 0 ? "&ndash;" : `&minus;${pontosLider - linha.pontos}`}</td>
                <td class="col-pts"><span class="pts">${linha.pontos}</span></td>
            </tr>`;
    }).join("");

    return `
        <table class="marcador">
            <thead>
                <tr>
                    <th class="col-pos">#</th>
                    <th>Equipa</th>
                    <th class="col-ultima numero">Última</th>
                    <th class="col-atras numero">Para o 1.º</th>
                    <th class="col-pts">Pontos</th>
                </tr>
            </thead>
            <tbody>${corpo}</tbody>
        </table>`;
}
