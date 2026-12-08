"use strict";

/* O jantar, nas três páginas da classificação (gestor, treinador e link
   público) e na página da equipa: quem está a caminho de o pagar e as contas
   de cada um para fugir dele. Os números vêm do servidor (JantarService), que
   simula as jornadas que faltam; aqui só se desenham.

   Usa o clsTexto() do classificacao.js, que tem de vir antes. */

/* "23%", e nos extremos "<1%" e ">99%": com jornadas por jogar, 0% e 100%
   prometiam uma certeza que a simulação não dá. Com a época acabada é o
   veredicto, e aí vale o número redondo. */
function textoProbabilidade(p, faltam) {
    if (p == null) {
        return "";
    }
    if (faltam > 0) {
        if (p < 1) {
            return "<1%";
        }
        if (p > 99) {
            return ">99%";
        }
    }
    return `${Math.round(p)}%`;
}

/**
 * O cartão "Quem paga o jantar?", ou "" quando não há nada a mostrar.
 *
 * opcoes = {
 *   gestor: mostra o convite a dizer quantas jornadas tem a época,
 *   minhas: ids das equipas a realçar
 * }
 */
function cartaoJantar(previsao, opcoes) {
    const o = opcoes || {};
    if (!previsao || !previsao.zona) {
        return "";
    }
    // O convite (exportarConvitePng) só precisa da zona, por isso aparece
    // mesmo sem as hipóteses calculadas.
    const cabecalho = `
        <div class="cabecalho-jantar">
            <h3>Quem paga o jantar?</h3>
            <button class="botao pequeno" data-exportar-png="convite" type="button">Convite do jantar</button>
        </div>`;
    const soConvite = (texto) => `
        <section class="cartao-jantar painel-avisos">
            ${cabecalho}
            <p class="ajuda">${texto}</p>
        </section>`;
    if (previsao.jornadasQueFaltam == null) {
        return soConvite(o.gestor
            ? "Diz por baixo da tabela quantas jornadas oficiais tem a época, e a Quota passa a calcular as hipóteses de cada equipa pagar o jantar."
            : "O convite leva quem pagaria o jantar se a época acabasse hoje.");
    }
    const comNumero = previsao.equipas.filter((e) => e.probabilidade != null);
    if (!comNumero.length) {
        return soConvite("As hipóteses aparecem quando fechar a primeira jornada que conta.");
    }

    const faltam = previsao.jornadasQueFaltam;
    const minhas = new Set(o.minhas || []);
    // As da zona e as que ainda têm alguma hipótese de lá ir parar, as mais
    // aflitas primeiro. Quem está a salvo não entra: a lista é do jantar.
    const linhas = [...comNumero]
        .filter((e) => e.naZona || e.probabilidade >= 1)
        .sort((a, b) => b.probabilidade - a.probabilidade || b.lugar - a.lugar)
        .slice(0, previsao.zona + 3);

    const explicacao = faltam === 0
        ? "Época acabada. Estes pagam o jantar."
        : `Hipóteses de acabar na zona do jantar, simulando ${faltam === 1 ? "a última jornada" : `as ${faltam} jornadas que faltam`}
           a partir dos pontos de cada equipa. Só contam jornadas fechadas.`;

    return `
        <section class="cartao-jantar painel-avisos">
            ${cabecalho}
            <p class="ajuda">${explicacao}</p>
            <ul class="lista-jantar">
                ${linhas.map((e) => {
                    const minha = e.equipaId && minhas.has(e.equipaId);
                    const p = Math.max(0, Math.min(100, e.probabilidade));
                    const grau = p >= 50 ? "alto" : p >= 15 ? "medio" : "baixo";
                    return `
                        <li class="${minha ? "minha-equipa" : ""}">
                            <span class="nome-jantar">${clsTexto(e.equipa)}${minha ? ' <span class="a-tua">a tua</span>' : ""}</span>
                            <span class="barra-jantar" aria-hidden="true"><span class="${grau}" style="width:${p}%"></span></span>
                            <span class="pct-jantar">${textoProbabilidade(e.probabilidade, faltam)}</span>
                        </li>`;
                }).join("")}
            </ul>
        </section>`;
}

/* Para a página da equipa: a probabilidade e a frase da salvação dela, ou "". */
function contasDoJantar(previsao, equipaId) {
    if (!previsao || !previsao.zona || previsao.jornadasQueFaltam == null) {
        return "";
    }
    const dela = previsao.equipas.find((e) => e.equipaId === equipaId);
    if (!dela || !dela.contas) {
        return "";
    }
    const p = dela.probabilidade == null || previsao.jornadasQueFaltam === 0 ? ""
        : `<strong>${textoProbabilidade(dela.probabilidade, previsao.jornadasQueFaltam)}</strong> de hipóteses de pagar o jantar. `;
    return `
        <section class="contas-jantar painel-avisos">
            <h3>O jantar</h3>
            <p>${p}${clsTexto(dela.contas)}</p>
        </section>`;
}
