"use strict";

/* A página do link público da classificação. Só leitura, sem sessão: lê o
   código do próprio endereço (/l/<código>) e pede os dados da liga. */

const $ = (seletor) => document.querySelector(seletor);

function texto(valor) {
    const div = document.createElement("div");
    div.textContent = valor == null ? "" : String(valor);
    return div.innerHTML;
}

const codigo = decodeURIComponent(location.pathname.split("/").filter(Boolean).pop() || "");
let liga = null;
/* O que /jantar devolveu, para o convite saber quantas jornadas faltam. */
let jantarPrevisto = null;

function indisponivel() {
    Carregamento.pronto();
    $("#liga-nome").textContent = "Link indisponível";
    $("#liga-sub").textContent = "";
    $("#indisponivel").classList.remove("oculto");
}

function desenharClassificacao() {
    const linhas = liga.classificacao;
    if (!linhas.length) {
        $("#tabela-classificacao").innerHTML = `<p class="ajuda">Ainda não há equipas.</p>`;
        return;
    }
    // A mesma tabela das páginas do gestor e do treinador (classificacao.js),
    // sem treinadores: o link anda por grupos de WhatsApp.
    $("#tabela-classificacao").innerHTML = tabelaClassificacao(linhas, {
        zonaJantar: liga.zonaJantar,
        badgeDesistente: () => `<span class="treinador">Desistiu</span>`
    });
    fetch(`/api/publico/ligas/${encodeURIComponent(codigo)}/jantar`)
        .then((resposta) => (resposta.ok ? resposta.json() : null))
        .then((previsao) => {
            jantarPrevisto = previsao;
            $("#cartao-jantar").innerHTML = cartaoJantar(previsao);
        })
        .catch(() => { $("#cartao-jantar").innerHTML = ""; });
}

function desenharJornada() {
    const numero = Number($("#escolher-jornada").value);
    const jornada = liga.jornadas.find((j) => j.numero === numero);
    if (!jornada) {
        $("#tabela-jornada").innerHTML = "";
        return;
    }
    $("#tabela-jornada").innerHTML = `
        ${jornada.corrigida ? `<p class="ajuda">Esta jornada foi corrigida pelo gestor depois de fechar.</p>` : ""}
        <div class="tabela-rolavel">
            <table>
                <thead><tr><th class="posicao">Pos</th><th>Equipa</th><th class="numero">Pontos</th></tr></thead>
                <tbody>
                    ${jornada.resultados.map((r) => `
                        <tr>
                            <td class="posicao">${r.posicao}</td>
                            <td><strong>${texto(r.equipa)}</strong></td>
                            <td class="numero">${r.pontuacao}</td>
                        </tr>`).join("")}
                </tbody>
            </table>
        </div>`;
}

function desenhar() {
    document.title = `${liga.nome}: classificação · Quota`;
    $("#liga-nome").textContent = liga.nome;
    const jornadas = liga.jornadas.length;
    $("#liga-sub").textContent = (liga.terminada ? "Classificação final" : "Classificação")
        + ` · ${jornadas} ${jornadas === 1 ? "jornada fechada" : "jornadas fechadas"}`;

    if (liga.temLogo) {
        const logo = $("#liga-logo");
        logo.src = `/api/publico/ligas/${encodeURIComponent(codigo)}/logo`;
        logo.alt = `Logo da ${liga.nome}`;
        logo.classList.remove("oculto");
        $("#emblema").classList.add("oculto");
    }

    Carregamento.pronto();
    $("#bloco-classificacao").classList.remove("oculto");
    desenharClassificacao();
    // Sem ids na página pública: as equipas vão pelo nome, único na liga.
    Rivalidade.desenhar($("#painel-rivalidade"), {
        equipas: liga.classificacao.map((linha) => ({ chave: linha.equipa, nome: linha.equipa })),
        url: (a, b) => `/api/publico/ligas/${encodeURIComponent(codigo)}/rivalidade?a=${encodeURIComponent(a)}&b=${encodeURIComponent(b)}`
    });

    if (jornadas) {
        $("#escolher-jornada").innerHTML = liga.jornadas.map((j) => `
            <option value="${j.numero}">Jornada ${j.numero}${j.treino ? " (treino)" : ""}</option>`).join("");
        $("#bloco-jornadas").classList.remove("oculto");
        desenharJornada();
    }
}

$("#escolher-jornada").addEventListener("change", desenharJornada);

document.addEventListener("click", (evento) => {
    const botao = evento.target.closest("[data-exportar-png]");
    if (!botao || !liga) {
        return;
    }
    const logo = liga.temLogo ? `/api/publico/ligas/${encodeURIComponent(codigo)}/logo` : null;
    botao.disabled = true;
    const numero = Number($("#escolher-jornada").value);
    const tipo = botao.dataset.exportarPng;
    const trabalho = tipo === "convite"
        ? exportarConvitePng(liga.nome, liga.classificacao, liga.zonaJantar, logo,
            jantarPrevisto ? jantarPrevisto.jornadasQueFaltam : null)
        : tipo === "geral"
        ? exportarGeralPng(liga.nome, liga.classificacao, liga.jornadas, logo, liga.zonaJantar)
        : exportarJornadaPng(liga.nome, liga.jornadas.find((j) => j.numero === numero), logo);
    trabalho.catch(() => null).finally(() => { botao.disabled = false; });
});

(async () => {
    try {
        const resposta = await fetch(`/api/publico/ligas/${encodeURIComponent(codigo)}`);
        if (!resposta.ok) {
            indisponivel();
            return;
        }
        liga = await resposta.json();
        desenhar();
    } catch (erro) {
        $("#liga-sub").textContent = "";
        Carregamento.falhou(erro);
    }
})();
