"use strict";

const estado = { eu: null, dividas: null };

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

function formatoMoeda(valor) {
    return new Intl.NumberFormat("pt-PT", { style: "currency", currency: "EUR" }).format(valor ?? 0);
}

/* O estado vem do servidor em versais (ATIVA, FECHADA); na etiqueta lê-se
   como uma palavra normal, "Ativa", "Fechada". */
function nomeEstado(estadoTexto) {
    const nomes = { SEM_DIVIDA: "Sem dívida" };
    const s = String(estadoTexto || "");
    return nomes[s] || s.charAt(0) + s.slice(1).toLowerCase().replace(/_/g, " ");
}

function badge(estadoTexto) {
    const cores = { PENDENTE: "amarelo", RESOLVIDA: "verde" };
    return `<span class="badge ${cores[estadoTexto] || ""}">${texto(nomeEstado(estadoTexto))}</span>`;
}

/* O mesmo que a vista do gestor mostra (app.js), para os dois lerem a mesma
   coisa: as cobranças de época e os acertos levam o nome próprio. */
function badgeTipoBloco(tipo, nome) {
    if (tipo === "INSCRICAO") {
        return `<span class="badge azul">Inscrição</span>`;
    }
    if (tipo === "CLASSIFICACAO") {
        return `<span class="badge amarelo">${texto(nome || "Época")}</span>`;
    }
    if (tipo === "ACERTO") {
        return `<span class="badge vermelho" title="Lançado quando o gestor corrigiu uma jornada já cobrada">${texto(nome || "Acerto")}</span>`;
    }
    return `<span class="badge">Período</span>`;
}

function dataCurta(instante) {
    return new Date(instante).toLocaleDateString("pt-PT", { day: "numeric", month: "numeric" });
}

/* Como pagar a esta liga, com um botão de copiar ao lado do IBAN e do MB
   Way: copiar à mão um IBAN de 25 caracteres no telemóvel é como se trocam
   algarismos. */
function desenharComoPagar(pagamento) {
    if (!pagamento) {
        return "";
    }
    const linha = (rotulo, valor) => `
        <div class="dado-pagamento">
            <span class="ajuda">${rotulo}</span>
            <strong>${texto(valor)}</strong>
            <button class="botao pequeno" type="button" data-copiar="${texto(valor.replace(/\s/g, ""))}">Copiar</button>
        </div>`;
    return `
        <div class="como-pagar">
            <h4 class="titulo-seccao">Como pagar</h4>
            ${pagamento.iban ? linha("IBAN", pagamento.iban) : ""}
            ${pagamento.mbway ? linha("MB Way", pagamento.mbway) : ""}
            ${pagamento.nota ? `<p class="ajuda texto-correcao">${texto(pagamento.nota)}</p>` : ""}
        </div>`;
}

/* "Já paguei": aparece enquanto houver blocos por pagar que ainda não foram
   avisados. Depois de avisar, diz quando, e que falta o gestor confirmar. */
function desenharJaPaguei(divida) {
    if (!divida.id) {
        return "";
    }
    const porPagar = divida.blocos.filter((b) => b.estado === "PENDENTE" && Number(b.valor) > 0);
    if (!porPagar.length) {
        return "";
    }
    const porAvisar = porPagar.filter((b) => !b.pagamentoAvisadoEm);
    const avisados = porPagar.filter((b) => b.pagamentoAvisadoEm);
    const ultimo = avisados.map((b) => b.pagamentoAvisadoEm).sort().pop();
    return `
        <div class="barra-acoes">
            ${porAvisar.length
                ? `<button class="botao pequeno primario" type="button" data-ja-paguei="${divida.id}">Já paguei</button>
                   <span class="ajuda">Avisa o gestor. Fica por pagar até ele confirmar que recebeu.</span>`
                : `<span class="ajuda">Avisaste o gestor em ${dataCurta(ultimo)}. Fica por pagar até ele confirmar que recebeu.</span>`}
        </div>`;
}

function desenharDividas() {
    const equipas = estado.dividas.equipas;
    $("#total-geral").textContent = formatoMoeda(estado.dividas.totalGeral);

    if (!equipas.length) {
        $("#lista-minhas-equipas").innerHTML = `<p class="ajuda">Ainda não treinas nenhuma equipa.</p>`;
        return;
    }

    $("#lista-minhas-equipas").classList.add("pilha");
    $("#lista-minhas-equipas").innerHTML = equipas.map((divida) => `
        <div class="detalhe-jornada">
            <h3>${texto(divida.equipaNome)} <span class="ajuda">&middot; ${texto(divida.ligaNome)}</span></h3>
            <p class="ajuda">Total pendente: <strong>${formatoMoeda(divida.totalPendente)}</strong> ${badge(divida.estado)}${Number(divida.totalPendente) < 0
                ? " &middot; tens crédito: é a liga que te deve isto, de um acerto a teu favor." : ""}</p>
            ${desenharJaPaguei(divida)}
            ${Number(divida.totalPendente) > 0 ? desenharComoPagar(divida.pagamento) : ""}
            ${divida.blocos.length ? `
                <div class="tabela-rolavel">
                    <table>
                        <thead>
                            <tr><th class="numero">Nº</th><th>Tipo</th><th class="numero">Valor</th><th>Estado</th></tr>
                        </thead>
                        <tbody>
                            ${divida.blocos.map((bloco) => `
                                <tr>
                                    <td class="numero">${bloco.numeroBloco}</td>
                                    <td>${badgeTipoBloco(bloco.tipo, bloco.nome)}</td>
                                    <td class="numero">${formatoMoeda(bloco.valor)}</td>
                                    <td>${badge(bloco.estado)}${bloco.estado === "PENDENTE" && bloco.pagamentoAvisadoEm
                                        ? ` <span class="badge azul">Avisaste &middot; ${dataCurta(bloco.pagamentoAvisadoEm)}</span>` : ""}</td>
                                </tr>`).join("")}
                        </tbody>
                    </table>
                </div>` : `<p class="ajuda">Ainda não há blocos.</p>`}
        </div>`).join("");
}

document.addEventListener("click", (evento) => {
    const copiar = evento.target.closest("[data-copiar]");
    if (copiar) {
        (navigator.clipboard ? navigator.clipboard.writeText(copiar.dataset.copiar) : Promise.reject())
            .then(() => mostrarAlerta("Copiado.", "sucesso"))
            .catch(() => mostrarAlerta("Não deu para copiar: seleciona o texto e copia-o à mão."));
        return;
    }
    const botao = evento.target.closest("[data-ja-paguei]");
    if (!botao || botao.disabled) {
        return;
    }
    if (!confirm("Avisar o gestor de que já pagaste o que esta equipa tem por pagar?")) {
        return;
    }
    botao.disabled = true;
    executar(async () => {
        try {
            await api(`/api/minhas-dividas/${botao.dataset.jaPaguei}/ja-paguei`, { method: "POST" });
            estado.dividas = await api("/api/minhas-dividas");
            desenharDividas();
            mostrarAlerta("Gestor avisado. Os blocos ficam por pagar até ele confirmar.", "sucesso");
        } finally {
            botao.disabled = false;
        }
    });
});

$("#btn-sair").addEventListener("click", () => {
    executar(async () => {
        await api("/api/auth/logout", { method: "POST" });
        window.location.href = "/login.html";
    });
});

async function iniciar() {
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

    estado.dividas = await api("/api/minhas-dividas");
    Carregamento.pronto();
    desenharDividas();
}

executar(async () => {
    try {
        await iniciar();
    } catch (erro) {
        if (!Carregamento.falhou(erro)) {
            throw erro;
        }
    }
});
