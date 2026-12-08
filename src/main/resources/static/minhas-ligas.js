"use strict";

const estado = {
    eu: null,
    ligas: [],
    ligaId: null,
    detalhe: null,
    jornadaId: null,
    tab: "classificacao"
};

const $ = (s) => document.querySelector(s);

function texto(valor) {
    return String(valor ?? "").replace(/[&<>"']/g, (c) => ({
        "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
    })[c]);
}

function tokenCsrf() {
    const par = document.cookie.split("; ").find((c) => c.startsWith("XSRF-TOKEN="));
    return par ? decodeURIComponent(par.split("=").slice(1).join("=")) : null;
}

async function api(caminho, opcoes = {}) {
    const cabecalhos = { "Content-Type": "application/json" };
    const token = tokenCsrf();
    if (token) {
        cabecalhos["X-XSRF-TOKEN"] = token;
    }
    const resposta = await fetch(caminho, { headers: cabecalhos, ...opcoes });

    if (resposta.status === 401) {
        window.location.href = "/login.html";
        throw new Error("Sessão terminada.");
    }
    if (resposta.status === 204) {
        return null;
    }

    const corpo = await resposta.json().catch(() => null);
    if (!resposta.ok) {
        throw new Error((corpo && corpo.mensagem) || `Erro ${resposta.status}`);
    }
    return corpo;
}

let temporizador = null;

function mostrarAlerta(mensagem, tipo = "erro") {
    const alerta = $("#alerta");
    alerta.textContent = mensagem;
    alerta.className = `alerta ${tipo === "sucesso" ? "sucesso" : ""}`;
    clearTimeout(temporizador);
    temporizador = setTimeout(() => alerta.classList.add("oculto"), 4500);
}

async function executar(acao) {
    try {
        await acao();
    } catch (erro) {
        mostrarAlerta(erro.message);
    }
}

function plural(n, singular, pluralForma) {
    return `${n} ${n === 1 ? singular : pluralForma}`;
}

function formatoMoeda(valor) {
    return new Intl.NumberFormat("pt-PT", { style: "currency", currency: "EUR" }).format(valor ?? 0);
}

/* O pote é da liga toda, não das equipas desta conta: são valores agregados,
   não dizem quanto cada equipa deve. Escondido numa liga que não cobra nada. */
function desenharPote(pote) {
    const mostrador = $("#mostrador-pote");
    const temDinheiro = Boolean(pote) && Number(pote.total) > 0;

    mostrador.classList.toggle("oculto", !temDinheiro);
    if (!temDinheiro) {
        mostrador.innerHTML = "";
        return;
    }

    mostrador.innerHTML = `
        <div class="valor-pote">
            <span class="rotulo-pote">Total</span>
            <strong class="numero">${formatoMoeda(pote.total)}</strong>
        </div>
        <div class="valor-pote pago">
            <span class="rotulo-pote">Pago</span>
            <strong class="numero">${formatoMoeda(pote.pago)}</strong>
        </div>
        <div class="valor-pote por-pagar">
            <span class="rotulo-pote">Dívidas</span>
            <strong class="numero">${formatoMoeda(pote.porPagar)}</strong>
        </div>`;
}

/* O estado vem do servidor em versais (ATIVA, FECHADA); na etiqueta lê-se
   como uma palavra normal, "Ativa", "Fechada". */
function nomeEstado(estadoTexto) {
    const nomes = { SEM_DIVIDA: "Sem dívida" };
    const s = String(estadoTexto || "");
    return nomes[s] || s.charAt(0) + s.slice(1).toLowerCase().replace(/_/g, " ");
}

function badgeEstado(estadoTexto) {
    const cores = {
        ATIVA: "verde",
        DESATIVADA: "vermelho",
        DESISTENTE: "vermelho",
        ABERTA: "verde",
        FECHADA: "azul",
        DESEMPATE: "amarelo",
        TREINO: "amarelo",
        OFICIAL: "azul"
    };
    return `<span class="badge ${cores[estadoTexto] || ""}">${texto(nomeEstado(estadoTexto))}</span>`;
}

/* ------------------------------------------------------------- carregar --- */

/* Qual a liga a abrir quando a página carrega.

   Enquanto não havia nenhuma, quem tinha uma liga só entrava sempre no mesmo
   ecrã vazio a dizer-lhe para escolher uma da lista ao lado — a única que lá
   estava. Guarda-se a última aberta porque quem gere duas ou três ligas passa
   os dias numa delas.

   O localStorage pode rebentar (janela privada, cookies bloqueados) e isto é
   uma comodidade, não uma funcionalidade: se falhar, abre-se a primeira. */
const LIGA_GUARDADA = "quota.liga-treinada";

function ligaLembrada() {
    try {
        return window.localStorage.getItem(LIGA_GUARDADA);
    } catch {
        return null;
    }
}

function lembrarLiga(id) {
    try {
        window.localStorage.setItem(LIGA_GUARDADA, id);
    } catch {
        /* sem memória, paciência */
    }
}

function escolherLigaInicial() {
    if (estado.ligaId || !estado.ligas.length) {
        return;
    }
    const guardada = ligaLembrada();
    const lembrada = estado.ligas.find((liga) => liga.id === guardada);
    estado.ligaId = (lembrada || estado.ligas[0]).id;
}

async function carregarLigas() {
    estado.ligas = await api("/api/minhas-ligas");
    escolherLigaInicial();
    desenharLigas();
}

async function carregarDetalhe() {
    if (!estado.ligaId) {
        return;
    }
    estado.detalhe = await api(`/api/minhas-ligas/${estado.ligaId}`);

    const jornadas = estado.detalhe.jornadas;
    if (!jornadas.some((j) => j.id === estado.jornadaId)) {
        const aberta = jornadas.find((j) => j.estado !== "FECHADA");
        estado.jornadaId = aberta ? aberta.id : (jornadas.length ? jornadas[jornadas.length - 1].id : null);
    }

    desenharDetalhe();
}

/* -------------------------------------------------------------- desenho --- */

function desenharLigas() {
    const lista = $("#lista-ligas");

    if (!estado.ligas.length) {
        lista.innerHTML = `<li class="ajuda">Ainda não treinas nenhuma equipa.</li>`;
        return;
    }

    lista.innerHTML = estado.ligas.map((liga) => `
        <li>
            <button class="cartao-liga ${liga.id === estado.ligaId ? "selecionado" : ""}" data-liga="${liga.id}">
                <strong>${texto(liga.nome)}</strong>
                <small>${liga.totalEquipas}/${liga.maxEquipas} equipas &middot; ${plural(liga.totalJornadas, "jornada", "jornadas")}</small>
                ${badgeEstado(liga.estado)}
            </button>
        </li>
    `).join("");
}

function desenharDetalhe() {
    const detalhe = estado.detalhe;

    $("#sem-liga").classList.toggle("oculto", Boolean(detalhe));
    $("#detalhe-liga").classList.toggle("oculto", !detalhe);

    if (!detalhe) {
        return;
    }

    const liga = detalhe.liga;

    $("#liga-titulo").textContent = liga.nome;
    $("#liga-badges").innerHTML = [
        badgeEstado(liga.estado),
        `<span class="badge">${liga.totalEquipas}/${liga.maxEquipas} equipas</span>`,
        `<span class="badge">${liga.equipasAtivas} ativas</span>`,
        `<span class="badge">${plural(liga.totalJornadas, "jornada", "jornadas")}</span>`
    ].join("");

    desenharPote(detalhe.pote);
    desenharClassificacao(detalhe.classificacao);
    desenharEquipas(detalhe.equipas);
    desenharJornadas(detalhe.jornadas);
    desenharJornadaSelecionada();
}

function desenharClassificacao(classificacao) {
    if (!classificacao.length) {
        $("#tabela-classificacao").innerHTML = `<p class="ajuda">Sem equipas para classificar.</p>`;
        return;
    }

    $("#tabela-classificacao").innerHTML = `
        <div class="barra-exportar">
            <button class="botao pequeno" data-exportar-png="geral" type="button">Exportar imagem</button>
        </div>
        <div class="tabela-rolavel">
            <table class="marcador">
                <thead>
                    <tr>
                        <th class="col-pos">Pos</th>
                        <th>Equipa</th>
                        <th class="col-estado">Estado</th>
                        <th class="col-pts">Pts</th>
                    </tr>
                </thead>
                <tbody>
                    ${classificacao.map((linha) => `
                        <tr class="${linha.posicao === 1 && linha.estado !== "DESISTENTE" ? "lider" : ""}${linha.estado === "DESISTENTE" ? " linha-desistente" : ""}">
                            <td class="col-pos"><span class="pos">${linha.posicao}</span></td>
                            <td class="col-equipa">
                                <span class="equipa">${texto(linha.equipa)}</span>
                                <span class="treinador">${texto(linha.treinador)}</span>
                            </td>
                            <td class="col-estado">${badgeEstado(linha.estado)}</td>
                            <td class="col-pts"><span class="pts">${linha.pontos}</span></td>
                        </tr>
                    `).join("")}
                </tbody>
            </table>
        </div>`;
}

function desenharEquipas(equipas) {
    if (!equipas.length) {
        $("#tabela-equipas").innerHTML = `<p class="ajuda">Ainda não há equipas nesta liga.</p>`;
        return;
    }

    $("#tabela-equipas").innerHTML = `
        <div class="tabela-rolavel">
            <table>
                <thead>
                    <tr><th>Equipa</th><th>Treinador</th><th>Estado</th></tr>
                </thead>
                <tbody>
                    ${equipas.map((equipa) => `
                        <tr class="${equipa.estado === "DESISTENTE" ? "linha-desistente" : ""}">
                            <td><strong>${texto(equipa.nome)}</strong></td>
                            <td>${texto(equipa.treinador)}</td>
                            <td>${badgeEstado(equipa.estado)}</td>
                        </tr>
                    `).join("")}
                </tbody>
            </table>
        </div>`;
}

function desenharJornadas(jornadas) {
    const lista = $("#lista-jornadas");

    if (!jornadas.length) {
        lista.innerHTML = `<p class="ajuda">Sem jornadas abertas.</p>`;
        return;
    }

    lista.innerHTML = jornadas.map((jornada) => `
        <button class="cartao-jornada ${jornada.id === estado.jornadaId ? "selecionado" : ""}" data-jornada="${jornada.id}">
            <strong>Jornada ${jornada.numero}</strong>
            <small>${jornada.treino ? "Treino" : "Oficial"} &middot; ${plural(jornada.resultados.length, "resultado", "resultados")}</small>
            ${badgeEstado(jornada.estado)}
        </button>
    `).join("");
}

function desenharJornadaSelecionada() {
    const painel = $("#detalhe-jornada");
    const jornada = estado.detalhe.jornadas.find((j) => j.id === estado.jornadaId);

    if (!jornada) {
        painel.innerHTML = `<p class="ajuda">Escolhe uma jornada para ver os resultados.</p>`;
        return;
    }

    const fechada = jornada.estado === "FECHADA";
    const emDesempate = jornada.estado === "DESEMPATE";
    // Em desempate as posições já estão atribuídas (partilhadas por quem
    // empatou), por isso ordena-se por elas e não pela pontuação.
    const comPosicoes = fechada || emDesempate;
    const pontosPorEquipa = new Map(jornada.resultados.map((r) => [r.equipaId, r]));

    const linhas = estado.detalhe.equipas
        .filter((equipa) => equipa.estado === "ATIVA" || pontosPorEquipa.has(equipa.id))
        .slice()
        .sort((a, b) => {
            const ra = pontosPorEquipa.get(a.id);
            const rb = pontosPorEquipa.get(b.id);
            const va = comPosicoes ? (ra && ra.posicao ? ra.posicao : Infinity) : (ra ? -ra.pontuacao : Infinity);
            const vb = comPosicoes ? (rb && rb.posicao ? rb.posicao : Infinity) : (rb ? -rb.pontuacao : Infinity);
            // Duas equipas sem resultado davam Infinity menos Infinity, ou
            // seja NaN, e um comparador com NaN deixa a ordem ao acaso. Como
            // NaN é falso, o nome desempata.
            return (va - vb) || a.nome.localeCompare(b.nome, "pt");
        })
        .map((equipa) => {
            const resultado = pontosPorEquipa.get(equipa.id);
            return `
                <tr>
                    <td class="posicao">${resultado && resultado.posicao ? resultado.posicao : "&ndash;"}</td>
                    <td><strong>${texto(equipa.nome)}</strong></td>
                    <td class="numero">${resultado ? resultado.pontuacao : "&ndash;"}</td>
                </tr>`;
        }).join("");

    painel.innerHTML = `
        <div class="titulo-com-acao">
            <h3>Jornada ${jornada.numero} ${badgeEstado(jornada.estado)} ${badgeEstado(jornada.tipo)}</h3>
            ${jornada.resultados.length
                ? `<button class="botao pequeno" data-exportar-png="jornada" type="button">Exportar imagem</button>` : ""}
        </div>
        <p class="ajuda">${emDesempate
            ? "Há equipas empatadas: o gestor tem de desfazer o empate para a jornada fechar."
            : (fechada
                ? "Jornada fechada — posições atribuídas por pontuação."
                : "Jornada ainda aberta — o gestor ainda pode alterar estes resultados.")}</p>
        <div class="tabela-rolavel">
            <table>
                <thead>
                    <tr><th class="posicao">Pos</th><th>Equipa</th><th class="numero">Pontos</th></tr>
                </thead>
                <tbody>${linhas || `<tr><td colspan="3" class="ajuda">Sem equipas ativas.</td></tr>`}</tbody>
            </table>
        </div>
        ${desenharHistoricoCorrecoes(jornada)}`;
}

/* As correções que o gestor fez a esta jornada depois de fechada. O treinador
   vê-as tal como o gestor: é o que explica uma posição ou um acerto que mudou
   depois de ele já ter olhado para a tabela. */
function desenharHistoricoCorrecoes(jornada) {
    if (!jornada.correcoes || !jornada.correcoes.length) {
        return "";
    }
    const linhas = jornada.correcoes.slice().reverse().map((correcao) => `
        <li>
            <small>${new Date(correcao.feitaEm).toLocaleString("pt-PT", { dateStyle: "short", timeStyle: "short" })}</small>
            <p class="texto-correcao">${texto(correcao.descricao)}</p>
        </li>`).join("");
    return `
        <div class="historico-correcoes">
            <h4 class="titulo-seccao">Correções</h4>
            <ol>${linhas}</ol>
        </div>`;
}

/* --------------------------------------------------------------- ações ---- */

function selecionarTab(tab) {
    estado.tab = tab;
    document.querySelectorAll(".separador")
        .forEach((botao) => botao.classList.toggle("ativo", botao.dataset.tab === tab));
    document.querySelectorAll(".tab")
        .forEach((seccao) => seccao.classList.toggle("oculto", seccao.id !== `tab-${tab}`));
}

document.querySelectorAll(".separador")
    .forEach((botao) => botao.addEventListener("click", () => selecionarTab(botao.dataset.tab)));

document.addEventListener("click", (evento) => {
    const alvo = evento.target.closest("[data-liga], [data-jornada]");
    if (!alvo) {
        return;
    }

    if (alvo.dataset.liga) {
        estado.ligaId = alvo.dataset.liga;
        lembrarLiga(estado.ligaId);
        estado.jornadaId = null;
        executar(async () => {
            await carregarDetalhe();
            desenharLigas();
        });
        return;
    }

    if (alvo.dataset.jornada) {
        estado.jornadaId = alvo.dataset.jornada;
        desenharJornadas(estado.detalhe.jornadas);
        desenharJornadaSelecionada();
    }
});

/* --------------------------------------------------------------- início --- */

$("#btn-sair").addEventListener("click", () => {
    executar(async () => {
        await api("/api/auth/logout", { method: "POST" });
        window.location.href = "/login.html";
    });
});

selecionarTab("classificacao");

executar(async () => {
    const resposta = await fetch("/api/auth/estado");
    if (!resposta.ok) {
        window.location.href = "/login.html";
        return;
    }
    estado.eu = await resposta.json();
    $("#gestor-nome").textContent = estado.eu.nome;
    if (estado.eu.admin) {
        $("#link-admin").classList.remove("oculto");
    }
    await carregarLigas();
    // A liga escolhida em carregarLigas ainda não tem detalhe nenhum lido.
    await carregarDetalhe();
});

/* Exportar a classificação geral, ou a jornada escolhida, como PNG (ver
   exportar-png.js). Sem logo: o logo só é servido a quem gere a liga. */
document.addEventListener("click", (evento) => {
    const botao = evento.target.closest("[data-exportar-png]");
    if (!botao || !estado.detalhe) {
        return;
    }
    const detalhe = estado.detalhe;
    botao.disabled = true;
    const trabalho = botao.dataset.exportarPng === "geral"
        ? exportarGeralPng(detalhe.liga.nome, detalhe.classificacao, detalhe.jornadas, null)
        : exportarJornadaPng(detalhe.liga.nome, detalhe.jornadas.find((j) => j.id === estado.jornadaId), null);
    trabalho
        .catch(() => mostrarAlerta("Não foi possível criar a imagem."))
        .finally(() => { botao.disabled = false; });
});
