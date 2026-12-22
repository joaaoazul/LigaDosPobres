"use strict";

/* As estatísticas de uma equipa: equipa.html?liga=<id>&equipa=<id>, e
   &vista=gestor quando vem da página do gestor. Lê o detalhe da liga (para a
   classificação e a zona do jantar) e a época da equipa, jornada fechada a
   jornada fechada, e desenha oito números e dois gráficos que se percorrem com
   o dedo. O dinheiro só aparece a quem treina a equipa. */

const $ = (s) => document.querySelector(s);

const parametros = new URLSearchParams(location.search);
const LIGA = parametros.get("liga");
const EQUIPA = parametros.get("equipa");
const GESTOR = parametros.get("vista") === "gestor";

const estado = { detalhe: null, linha: null, epoca: [], escolhida: 0, divida: null };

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
        const erro = new Error((corpo && corpo.mensagem) || `Erro ${resposta.status}`);
        erro.status = resposta.status;
        throw erro;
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

function formatoMoeda(valor) {
    return Number(valor || 0).toLocaleString("pt-PT", { style: "currency", currency: "EUR" });
}

function decimal(valor) {
    return Number(valor).toLocaleString("pt-PT", { minimumFractionDigits: 1, maximumFractionDigits: 1 });
}

const MENOS = "−";
const sinal = (n) => (n > 0 ? "+" : n < 0 ? MENOS : "") + Math.abs(n);

/* "T3" para um treino, "J5" para uma oficial: curto, para caber nos botões. */
const rotulo = (j) => `${j.treino ? "T" : "J"}${j.numero}`;

function listaCurta(rotulos) {
    if (!rotulos.length) {
        return "";
    }
    if (rotulos.length > 3) {
        return `${rotulos.slice(0, 2).join(", ")} e mais ${rotulos.length - 2}`;
    }
    return rotulos.length === 1 ? rotulos[0] : `${rotulos.slice(0, -1).join(", ")} e ${rotulos[rotulos.length - 1]}`;
}

/* ------------------------------------------------------------ números --- */

function numerosDaEpoca() {
    const { detalhe, linha, epoca } = estado;
    const jogadas = epoca.filter((j) => j.pontos != null);
    const ativas = detalhe.classificacao.filter((l) => l.estado !== "DESISTENTE");
    const lider = ativas[0];
    const desistente = linha.estado === "DESISTENTE";
    const numeros = [];

    if (jogadas.length) {
        const media = jogadas.reduce((s, j) => s + j.pontos, 0) / jogadas.length;
        const mediaLiga = jogadas.reduce((s, j) => s + j.mediaDaLiga, 0) / jogadas.length;
        numeros.push({ rotulo: "Média por jornada", valor: decimal(media), nota: `liga: ${decimal(mediaLiga)}` });
    } else {
        numeros.push({ rotulo: "Média por jornada", valor: "–", nota: "ainda não jogou" });
    }

    if (desistente) {
        numeros.push({ rotulo: "Para o 1.º", valor: "–", nota: "desistiu" });
    } else if (lider === linha) {
        const segundo = ativas[1];
        numeros.push({ rotulo: "Avanço para o 2.º", valor: segundo ? sinal(linha.pontos - segundo.pontos) : "–",
            nota: segundo ? segundo.equipa : "sem 2.º" });
    } else {
        numeros.push({ rotulo: "Para o 1.º", valor: MENOS + (lider.pontos - linha.pontos), nota: lider.equipa });
    }

    if (jogadas.length) {
        const melhor = jogadas.reduce((a, b) => (b.pontos > a.pontos ? b : a));
        const pior = jogadas.reduce((a, b) => (b.pontos < a.pontos ? b : a));
        const lugar = (j) => (j.lugar ? `, ${j.lugar}.º lugar` : "");
        numeros.push({ rotulo: "Melhor jornada", valor: String(melhor.pontos), nota: rotulo(melhor) + lugar(melhor) });
        numeros.push({ rotulo: "Pior jornada", valor: String(pior.pontos), nota: rotulo(pior) + lugar(pior) });
        const ganhas = jogadas.filter((j) => j.lugar === 1);
        const top3 = jogadas.filter((j) => j.lugar && j.lugar <= 3);
        numeros.push({ rotulo: "Jornadas ganhas", valor: String(ganhas.length), nota: `de ${jogadas.length}` });
        numeros.push({ rotulo: "Vezes no top 3", valor: String(top3.length), nota: listaCurta(top3.map(rotulo)) });
    }

    // A zona do jantar, contada com o tamanho que ela tem hoje.
    const zona = tamanhoZonaJantar(detalhe.liga.zonaJantar, ativas.length);
    if (zona && !desistente) {
        const limite = ativas.length - zona;
        const naZona = epoca.filter((j) => j.contaParaATabela && j.geral > limite);
        numeros.push({ rotulo: "Na zona do jantar", valor: String(naZona.length),
            nota: naZona.length ? `${naZona.length === 1 ? "jornada" : "jornadas"} (${listaCurta(naZona.map(rotulo))})` : "nunca, até agora" });
        const lugar = ativas.indexOf(linha);
        if (lugar < limite) {
            const primeiraDaZona = ativas[limite];
            numeros.push({ rotulo: "Folga para a zona", valor: sinal(linha.pontos - primeiraDaZona.pontos),
                nota: `pontos acima do ${limite + 1}.º` });
        } else {
            const ultimaSalva = ativas[limite - 1];
            numeros.push({ rotulo: "Para sair da zona", valor: MENOS + (ultimaSalva.pontos - linha.pontos),
                nota: `pontos até ao ${limite}.º` });
        }
    }
    return numeros;
}

/* ----------------------------------------------------------- gráficos --- */

/* O gráfico da posição é desenhado à largura real que tem no ecrã (e
   redesenhado se ela mudar): esticado com preserveAspectRatio, os pontos
   ficavam ovais e as letras achatadas. */
let LARGURA = 350;
const ALTURA_GERAL = 150;
const MARGEM_ESQ = 34;

function xDaJornada(k) {
    const n = estado.epoca.length;
    const util = LARGURA - MARGEM_ESQ - 10;
    return n === 1 ? MARGEM_ESQ + util / 2 : MARGEM_ESQ + (k * util) / (n - 1);
}

function desenharGraficoGeral() {
    LARGURA = Math.max(240, Math.round($("#grafico-geral").clientWidth) || 350);
    const epoca = estado.epoca;
    const equipas = Math.max(2, estado.detalhe.classificacao.length);
    const y = (lugar) => 12 + ((lugar - 1) * (ALTURA_GERAL - 25)) / (equipas - 1);
    const pontos = epoca.map((j, k) => [xDaJornada(k), y(j.geral)]);
    const linha = pontos.map(([x, yy]) => `${x.toFixed(1)},${yy.toFixed(1)}`).join(" ");
    const fundo = ALTURA_GERAL - 13;
    const meio = Math.ceil(equipas / 2);
    const s = estado.escolhida;
    const descricao = `Posição na geral depois de cada jornada: ${epoca.map((j) => `${j.geral}.º`).join(", ")}`;

    $("#grafico-geral").innerHTML = `
        <svg viewBox="0 0 ${LARGURA} ${ALTURA_GERAL}" role="img" aria-label="${texto(descricao)}">
            ${[1, meio, equipas].map((l) => `
                <line class="grelha" x1="${MARGEM_ESQ - 4}" y1="${y(l)}" x2="${LARGURA}" y2="${y(l)}"/>
                <text class="eixo" x="0" y="${y(l) + 4}">${l}.º</text>`).join("")}
            ${pontos.length > 1 ? `<polygon class="area" points="${xDaJornada(0)},${fundo} ${linha} ${xDaJornada(epoca.length - 1)},${fundo}"/>
            <polyline class="traco" points="${linha}"/>` : ""}
            <line class="cursor" x1="${pontos[s][0]}" y1="0" x2="${pontos[s][0]}" y2="${ALTURA_GERAL}"/>
            ${pontos.map(([x, yy], k) => `<circle class="ponto${k === s ? " escolhido" : ""}" cx="${x}" cy="${yy}" r="${k === s ? 6 : 3.5}"/>`).join("")}
        </svg>`;
}

function desenharGraficoPontos() {
    const epoca = estado.epoca;
    const maximo = Math.max(1, ...epoca.map((j) => Math.max(j.pontos || 0, j.mediaDaLiga)));
    const s = estado.escolhida;
    $("#grafico-pontos").innerHTML = epoca.map((j, k) => {
        const altura = j.pontos == null ? 0 : Math.round((j.pontos / maximo) * 100);
        const media = Math.round((j.mediaDaLiga / maximo) * 100);
        const acima = j.pontos != null && j.pontos >= j.mediaDaLiga;
        return `
            <div class="coluna${k === s ? " escolhida" : ""}">
                <span class="numero valor-coluna">${j.pontos == null ? "–" : j.pontos}</span>
                <div class="barra-area">
                    <div class="barra${acima ? " acima" : ""}" style="height:${altura}%"></div>
                    <div class="traco-media" style="bottom:${media}%"></div>
                </div>
            </div>`;
    }).join("");
}

function desenharBotoes() {
    const s = estado.escolhida;
    $("#botoes-jornada").innerHTML = estado.epoca.map((j, k) => `
        <button class="numero${k === s ? " escolhido" : ""}" type="button" data-jornada="${k}"
                aria-pressed="${k === s}">${rotulo(j)}</button>`).join("");
}

function desenharEscolhida() {
    const j = estado.epoca[estado.escolhida];
    const dif = j.pontos == null ? null : Math.round(j.pontos - j.mediaDaLiga);
    $("#jornada-escolhida").innerHTML = `
        <div><span>${j.treino ? "Treino" : "Jornada"}</span><strong class="numero destaque">${rotulo(j)}</strong></div>
        <div><span>Pontos</span><strong class="numero">${j.pontos == null ? "–" : j.pontos}</strong>
            ${dif == null ? "" : `<small class="numero ${dif >= 0 ? "sobe" : "desce"}">${sinal(dif)} liga</small>`}</div>
        <div><span>Na jornada</span><strong class="numero">${j.lugar ? ordinal(j.lugar) : "–"}</strong></div>
        <div><span>Na geral</span><strong class="numero">${j.geral ? ordinal(j.geral) : "–"}</strong>
            ${j.contaParaATabela ? "" : `<small>treino, não conta</small>`}</div>`;
}

function escolher(k) {
    const n = estado.epoca.length;
    const novo = Math.max(0, Math.min(n - 1, k));
    if (novo === estado.escolhida && $("#jornada-escolhida").innerHTML) {
        return;
    }
    estado.escolhida = novo;
    desenharEscolhida();
    desenharGraficoGeral();
    desenharGraficoPontos();
    desenharBotoes();
}

/* O dedo (ou o rato) a passar pelo gráfico escolhe a jornada mais perto. O
   gráfico só fica com os gestos de lado: o deslizar para cima e para baixo
   continua a rolar a página (touch-action: pan-y no CSS). */
function seguirDedo(elemento, indice) {
    const mover = (evento) => {
        const caixa = elemento.getBoundingClientRect();
        escolher(indice((evento.clientX - caixa.left) / caixa.width));
    };
    let arrastando = false;
    elemento.addEventListener("pointerdown", (evento) => {
        arrastando = true;
        try {
            elemento.setPointerCapture(evento.pointerId);
        } catch (e) {
            // Sem captura, o arrasto continua enquanto o dedo estiver em cima.
        }
        mover(evento);
    });
    elemento.addEventListener("pointermove", (evento) => {
        // No computador basta passar o rato; no telemóvel, arrastar o dedo.
        if (arrastando || evento.pointerType === "mouse") {
            mover(evento);
        }
    });
    const largar = () => { arrastando = false; };
    elemento.addEventListener("pointerup", largar);
    elemento.addEventListener("pointercancel", largar);
}

seguirDedo($("#grafico-geral"), (fracao) => {
    const x = fracao * LARGURA;
    let melhor = 0;
    estado.epoca.forEach((_, k) => {
        if (Math.abs(xDaJornada(k) - x) < Math.abs(xDaJornada(melhor) - x)) {
            melhor = k;
        }
    });
    return melhor;
});
seguirDedo($("#grafico-pontos"), (fracao) => Math.floor(fracao * estado.epoca.length));

let larguraAntes = 0;
window.addEventListener("resize", () => {
    const largura = $("#grafico-geral").clientWidth;
    if (estado.epoca.length && largura !== larguraAntes) {
        larguraAntes = largura;
        desenharGraficoGeral();
    }
});

$("#botoes-jornada").addEventListener("click", (evento) => {
    const botao = evento.target.closest("[data-jornada]");
    if (botao) {
        escolher(Number(botao.dataset.jornada));
    }
});

/* As setas do teclado também andam de jornada em jornada, nos botões. */
$("#botoes-jornada").addEventListener("keydown", (evento) => {
    if (evento.key !== "ArrowLeft" && evento.key !== "ArrowRight") {
        return;
    }
    evento.preventDefault();
    escolher(estado.escolhida + (evento.key === "ArrowRight" ? 1 : -1));
    const botao = $(`#botoes-jornada [data-jornada="${estado.escolhida}"]`);
    if (botao) {
        botao.focus();
    }
});

/* ------------------------------------------------------------ dinheiro --- */

function desenharDinheiro() {
    const caixa = $("#dinheiro-equipa");
    const divida = estado.divida;
    caixa.classList.toggle("oculto", !divida);
    if (!divida) {
        return;
    }
    const pago = divida.blocos
        .filter((b) => b.estado !== "PENDENTE")
        .reduce((s, b) => s + Number(b.valor), 0);
    caixa.innerHTML = `
        <div class="titulo-dinheiro"><h3>Dinheiro</h3><span class="ajuda">só tu vês isto</span></div>
        <div class="dois-numeros">
            <div><span>Já pago</span><strong class="numero verde">${formatoMoeda(pago)}</strong></div>
            <div><span>Por pagar</span><strong class="numero amarelo">${formatoMoeda(Math.max(0, Number(divida.totalPendente)))}</strong></div>
        </div>
        <a href="/minhas-dividas.html">Ver os blocos e como pagar</a>`;
}

/* ------------------------------------------------------------ medalhas --- */

/* Um desenho por medalha, no traço dos ícones da navegação. */
const ICONES_MEDALHA = {
    vencedor: "M8 4h8v5a4 4 0 0 1-8 0zM8 6H5c0 2.5 1.3 4 3 4M16 6h3c0 2.5-1.3 4-3 4M12 13v4M8 20h8M10 17h4",
    serie: "M12 3c.8 3.5 5 5 5 10a5 5 0 0 1-10 0c0-2.6 1.6-3.8 2-5.6 1 .9 1.7 1.8 2.8 2.1C12.2 7.6 11.4 5.2 12 3z",
    podio: "M3 20h18M5 20v-5h4v5M10 20V9h4v11M15 20v-3h4v3",
    regular: "M3 17l5-5 4 3 8-8M15 7h5v5",
    recorde: "M12 3l2.6 5.6 6 .7-4.5 4.1 1.2 6L12 16.5l-5.3 2.9 1.2-6-4.5-4.1 6-.7z",
    lider: "M4 19h16M5 16 4 7l5 4 3-6 3 6 5-4-1 9z",
    foguete: "M12 20V5M6 11l6-6 6 6",
    fuga: "M10 4H5v16h5M14 8l4 4-4 4M18 12H9",
    colher: "M15 3.5c2.5 0 4 1.8 3.4 4.2-.6 2.4-3.3 4.4-5.6 3.9L5 19.4 3.6 18l7.8-7.8c-.4-2.4 1.2-6.7 3.6-6.7z"
};

function desenharMedalhas() {
    const medalhas = estado.medalhas || [];
    $("#medalhas").classList.toggle("oculto", !medalhas.length);
    // As conquistadas primeiro, e a da vergonha no fim das conquistadas.
    const ordenadas = [...medalhas].sort((a, b) =>
        (b.conquistada - a.conquistada) || (a.daVergonha - b.daVergonha));
    $("#lista-medalhas").innerHTML = ordenadas.map((m) => `
        <li class="medalha ${m.conquistada ? "conquistada" : "por-conquistar"} ${m.daVergonha ? "vergonha" : ""}">
            <svg class="icone-medalha" viewBox="0 0 24 24" aria-hidden="true" focusable="false"><path d="${ICONES_MEDALHA[m.codigo] || ICONES_MEDALHA.recorde}"/></svg>
            <div>
                <strong>${texto(m.nome)}</strong>
                <span>${texto(m.conquistada ? m.detalhe : m.descricao)}</span>
            </div>
        </li>`).join("");
}

/* ------------------------------------------------------------- arranque --- */

function desenhar() {
    const { detalhe, linha } = estado;
    document.title = `${linha.equipa}: estatísticas · Quota`;
    Carregamento.pronto();
    $("#equipa").classList.remove("oculto");
    $("#equipa-sub").textContent = [detalhe.liga.nome, linha.treinador ? `treinador ${linha.treinador}` : ""]
        .filter(Boolean).join(" · ");
    $("#equipa-nome").textContent = linha.equipa;
    $("#equipa-lugar").innerHTML = linha.estado === "DESISTENTE" ? "Desistiu" : ordinal(linha.posicao);
    $("#equipa-seta").innerHTML = setaMovimento(linha.variacao);
    $("#equipa-pontos").textContent = linha.pontos;

    $("#numeros-equipa").innerHTML = numerosDaEpoca().map((n) => `
        <div>
            <span>${n.rotulo}</span>
            <strong class="numero">${texto(n.valor)}</strong>
            <small>${texto(n.nota)}</small>
        </div>`).join("");

    $("#jantar-equipa").innerHTML = contasDoJantar(estado.jantar, EQUIPA);

    const temEpoca = estado.epoca.length > 0;
    $("#epoca-vazia").classList.toggle("oculto", temEpoca);
    $("#epoca-graficos").classList.toggle("oculto", !temEpoca);
    if (temEpoca) {
        escolher(estado.epoca.length - 1);
    }
    desenharMedalhas();
    desenharDinheiro();
}

function naoEncontrada() {
    Carregamento.pronto();
    $("#sem-equipa").classList.remove("oculto");
}

(async () => {
    try {
        const sessao = await fetch("/api/auth/estado");
        if (!sessao.ok) {
            window.location.href = "/login.html";
            return;
        }
        const eu = await sessao.json();
        $("#gestor-nome").textContent = eu.nome;
        if (eu.admin) {
            $("#link-admin").classList.remove("oculto");
        }
        if (GESTOR) {
            // Vindo da página do gestor: volta para lá, e a navegação marca-a.
            $("#voltar").href = "/";
            document.querySelectorAll(".nav-topo a").forEach((a) => {
                if (a.getAttribute("href") === "/") {
                    a.setAttribute("aria-current", "page");
                } else {
                    a.removeAttribute("aria-current");
                }
            });
        }
        if (!LIGA || !EQUIPA) {
            naoEncontrada();
            return;
        }
        const base = GESTOR ? `/api/ligas/${encodeURIComponent(LIGA)}` : `/api/minhas-ligas/${encodeURIComponent(LIGA)}`;
        const [detalhe, epoca, medalhas, jantar] = await Promise.all([
            api(base),
            api(`${base}/equipas/${encodeURIComponent(EQUIPA)}/epoca`),
            // Sem medalhas nem jantar a página abre na mesma: são extras.
            api(`${base}/equipas/${encodeURIComponent(EQUIPA)}/medalhas`).catch(() => []),
            api(`${base}/jantar`).catch(() => null)
        ]);
        const linha = detalhe.classificacao.find((l) => l.equipaId === EQUIPA);
        if (!linha) {
            naoEncontrada();
            return;
        }
        estado.detalhe = detalhe;
        estado.linha = linha;
        estado.epoca = epoca;
        estado.medalhas = medalhas;
        estado.jantar = jantar;
        // O dinheiro, só da equipa de quem a treina.
        if (!GESTOR && (detalhe.minhasEquipas || []).includes(EQUIPA)) {
            const dividas = await api("/api/minhas-dividas").catch(() => null);
            estado.divida = dividas ? dividas.equipas.find((d) => d.equipaId === EQUIPA) || null : null;
        }
        desenhar();
    } catch (erro) {
        if (erro.status === 404 || erro.status === 403) {
            naoEncontrada();
            return;
        }
        if (!Carregamento.falhou(erro)) {
            mostrarAlerta(erro.message || "Não foi possível carregar a equipa.");
        }
    }
})();

$("#btn-sair").addEventListener("click", async () => {
    try {
        await api("/api/auth/logout", { method: "POST" });
    } finally {
        window.location.href = "/login.html";
    }
});
