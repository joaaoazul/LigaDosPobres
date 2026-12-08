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

function indisponivel() {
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
    $("#tabela-classificacao").innerHTML = `
        <div class="tabela-rolavel">
            <table class="marcador">
                <thead>
                    <tr><th class="col-pos">Pos</th><th>Equipa</th><th class="col-pts">Pts</th></tr>
                </thead>
                <tbody>
                    ${linhas.map((linha) => `
                        <tr class="${linha.posicao === 1 && !linha.desistente ? "lider" : ""}${linha.desistente ? " linha-desistente" : ""}">
                            <td class="col-pos"><span class="pos">${linha.posicao}</span></td>
                            <td class="col-equipa">
                                <span class="equipa">${texto(linha.equipa)}</span>
                                ${linha.desistente ? `<span class="treinador">Desistiu</span>` : ""}
                            </td>
                            <td class="col-pts"><span class="pts">${linha.pontos}</span></td>
                        </tr>`).join("")}
                </tbody>
            </table>
        </div>`;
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

    $("#bloco-classificacao").classList.remove("oculto");
    desenharClassificacao();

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
    const trabalho = botao.dataset.exportarPng === "geral"
        ? exportarGeralPng(liga.nome, liga.classificacao, liga.jornadas, logo)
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
        $("#liga-sub").textContent = "Não foi possível carregar a classificação. Tenta outra vez daqui a pouco.";
    }
})();
