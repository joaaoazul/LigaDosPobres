"use strict";

const estado = {
    gestor: null,
    ligas: [],
    ligaId: null,
    detalhe: null,
    jornadaId: null,
    tab: "classificacao",
    // Muda a cada gravação/remoção de logo, para rebentar a cache da <img>.
    logoV: 0,
    // Dívidas: regra da liga (null se ainda não definida) e a dívida de cada
    // equipa, por id — carregadas só quando o separador é aberto.
    regraDivida: null,
    dividas: new Map(),
    // Resultado do último "convidar em falta": fica à vista até ser fechado ou
    // até se mudar de liga, porque leva os links que o gestor vai copiar.
    convitesEmMassa: null,
    // As cobranças de época (Inverno/Verão) e em que pé estão.
    cobrancas: [],
    equipaDividaId: null,
    // Ordem que o gestor está a montar para desfazer um empate, antes de a
    // confirmar. Só existe enquanto a jornada escolhida estiver em desempate.
    desempate: null,
    // O mesmo, mas para o desempate manual da classificação geral (não de uma
    // jornada) — fica à vista enquanto houver equipas empatadas na liga
    // escolhida.
    desempateGeral: null,
    // A correção de uma jornada já fechada, enquanto o gestor a monta: as
    // pontuações novas (por equipa) e a ordem dos empates que elas deixarem.
    // Só vai para o servidor quando ele carrega em "Guardar correção".
    correcao: null
};

/* Emblema neutro para uma liga ainda sem logo — o mesmo anel+arco da marca,
   com as mesmas classes: a cor do acento é do CSS (--sinal), não repetida aqui,
   senão este era o único sinal da aplicação que não seguia o tema. */
const EMBLEMA_LIGA = `<svg class="emblema" viewBox="0 0 32 32" aria-hidden="true" focusable="false"><circle cx="16" cy="16" r="12" fill="none" stroke="currentColor" stroke-width="2.5" opacity="0.28"/><path class="arco" d="M16 4a12 12 0 0 1 10.392 6" fill="none" stroke-width="2.5" stroke-linecap="round"/></svg>`;

/* ---------------------------------------------------------------- API ---- */

function tokenCsrf() {
    const par = document.cookie.split("; ").find((c) => c.startsWith("XSRF-TOKEN="));
    return par ? decodeURIComponent(par.split("=").slice(1).join("=")) : null;
}

async function api(caminho, opcoes = {}) {
    // Num envio multipart é o browser que tem de definir o Content-Type, porque
    // só ele sabe o boundary; defini-lo aqui partia o upload.
    const cabecalhos = opcoes.body instanceof FormData ? {} : { "Content-Type": "application/json" };
    const token = tokenCsrf();
    if (token) {
        cabecalhos["X-XSRF-TOKEN"] = token;
    }

    const resposta = await fetch(caminho, { headers: cabecalhos, ...opcoes });

    // Sessão expirada ou inexistente: volta ao login em vez de falhar em silêncio.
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

/* ------------------------------------------------------------ auxiliares -- */

const $ = (seletor) => document.querySelector(seletor);

function texto(valor) {
    return String(valor ?? "").replace(/[&<>"']/g, (c) => ({
        "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
    })[c]);
}

let temporizadorAlerta = null;

function mostrarAlerta(mensagem, tipo = "erro") {
    const alerta = $("#alerta");
    alerta.textContent = mensagem;
    // "erro" é o estilo base da caixa; os outros tipos são variantes.
    alerta.className = `alerta ${tipo === "erro" ? "" : tipo}`;
    clearTimeout(temporizadorAlerta);
    temporizadorAlerta = setTimeout(() => alerta.classList.add("oculto"), 4500);
}

async function executar(acao) {
    try {
        await acao();
    } catch (erro) {
        mostrarAlerta(erro.message);
    }
}

/* Só interessa a quem cria ligas: um admin, ou uma conta só de treinador
   (convite aceite, sem podeCriarLigas), nunca fica sujeito à licença — ver
   Gestor.licencaAtiva no backend, esta condição espelha-a. */
function mostrarAvisoLicenca() {
    const aviso = $("#aviso-licenca");
    if (!estado.gestor.podeCriarLigas || estado.gestor.admin) {
        aviso.classList.add("oculto");
        return;
    }

    aviso.classList.remove("oculto");
    const expira = new Date(estado.gestor.licencaExpiraEm).toLocaleDateString("pt-PT");

    if (!estado.gestor.licencaAtiva) {
        aviso.className = "alerta";
        aviso.textContent = "A tua licença expirou. Contacta o administrador para renovar o acesso.";
    } else if (estado.gestor.emTrial) {
        aviso.className = "alerta aviso";
        aviso.textContent = `Restam ${estado.gestor.diasLicencaRestantes} dia(s) do teste gratuito (até ${expira}).`;
    } else {
        aviso.classList.add("oculto");
    }
}

/* O mesmo, com o botão desligado enquanto o pedido corre. Para as acções em que
   um duplo clique custa alguma coisa: emitir um convite duas vezes ao mesmo
   tempo dava duas credenciais para a mesma equipa, e agora que a base de dados
   só deixa viver uma, dava um conflito na cara de quem só carregou depressa. */
async function executarNoBotao(botao, acao) {
    if (botao.disabled) {
        return;
    }
    botao.disabled = true;
    try {
        await acao();
    } catch (erro) {
        mostrarAlerta(erro.message);
    } finally {
        // Quem manda no estado dos botões é o redesenho (ver desenharDetalhe):
        // devolver aqui um `false` cego reactivava um botão numa liga que
        // entretanto foi terminada.
        botao.disabled = ligaSoDeLeitura();
    }
}

function ligaSoDeLeitura() {
    return !estado.detalhe || estado.detalhe.liga.estado !== "ATIVA";
}

/* A área de transferência não existe fora de https (nem no localhost de alguns
   browsers), e quando existe pode recusar se a janela não estiver em foco.
   Devolve se conseguiu, para a mensagem não prometer uma cópia que não houve. */
async function copiar(valor) {
    if (!navigator.clipboard) {
        return false;
    }
    try {
        await navigator.clipboard.writeText(valor);
        return true;
    } catch {
        return false;
    }
}

function plural(n, singular, pluralForma) {
    return `${n} ${n === 1 ? singular : pluralForma}`;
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
        OFICIAL: "azul",
        PENDENTE: "amarelo",
        RESOLVIDA: "verde"
    };
    return `<span class="badge ${cores[estadoTexto] || ""}">${texto(nomeEstado(estadoTexto))}</span>`;
}

/* "8/12", para as marcas de "diz que pagou". */
function dataCurta(instante) {
    return new Date(instante).toLocaleDateString("pt-PT", { day: "numeric", month: "numeric" });
}

function badgeTipoBloco(tipo, nome) {
    if (tipo === "INSCRICAO") {
        return `<span class="badge azul">Inscrição</span>`;
    }
    // As cobranças de época levam o nome que o gestor lhes deu: na dívida
    // lê-se "Inverno", que é o que ele e o treinador reconhecem.
    if (tipo === "CLASSIFICACAO") {
        return `<span class="badge amarelo">${texto(nome || "Época")}</span>`;
    }
    // O acerto de uma correção de jornada leva o nome da jornada corrigida.
    if (tipo === "ACERTO") {
        return `<span class="badge vermelho" title="Lançado ao corrigir uma jornada já cobrada">${texto(nome || "Acerto")}</span>`;
    }
    return `<span class="badge">Período</span>`;
}

function formatoMoeda(valor) {
    return new Intl.NumberFormat("pt-PT", { style: "currency", currency: "EUR" }).format(valor ?? 0);
}

/* A tabela de valores tal como o EscalaColada a lê no servidor: uma linha por
   posição, com vírgula ou ponto decimal e o € opcional. Aqui só se lê o que o
   servidor já validou e devolveu, mas a leitura é a mesma para não haver duas
   ideias diferentes do que é uma linha válida. */
const LINHA_DA_TABELA = /^\s*(\d{1,3})\s*[-–—:.]\s*(\d+(?:[.,]\d{1,2})?)\s*(?:€|EUR|eur)?\s*$/;

function lerTabela(texto) {
    return String(texto ?? "")
        .split(/\r?\n/)
        .map((linha) => LINHA_DA_TABELA.exec(linha))
        .filter(Boolean)
        .map((encontrado) => Number(encontrado[2].replace(",", ".")));
}

/* Espelha RegraDivida.valorDaPosicao no backend: o valor desta posição pela
   escala em vigor — a tabela, se a regra usa uma, senão a fórmula. Usado só
   para mostrar uma prévia (a cobrança a sério continua a ser feita no
   servidor).

   Enquanto isto só sabia a fórmula, uma liga por tabela via a coluna Valor
   inteira a 0,00 €: os campos da fórmula estão todos a zero numa regra dessas,
   e a conta dava zero para toda a gente.

   Abaixo do fim da tabela repete-se a última linha, como lá: quem entra para
   lá das posições escritas paga o que paga o último.

   ultimaPosicao é a posição de quem ficou em último NESTA jornada — só serve
   para saber se esta é essa posição, e trocar pelo valorUltimoManual da
   regra (só em vigor com a fórmula). Sem esse valor definido, nada muda. */
function valorDaPosicao(regra, posicao, ultimaPosicao) {
    if (regra.escala === "TABELA") {
        const tabela = lerTabela(regra.tabela);
        if (!tabela.length) {
            return null;
        }
        return posicao <= tabela.length ? tabela[posicao - 1] : tabela[tabela.length - 1];
    }

    if (regra.valorUltimoManual != null && posicao === ultimaPosicao) {
        return regra.valorUltimoManual;
    }

    const escalao = Math.floor((posicao - 1) / regra.equipasPorEscalao);
    const valor = regra.valorInicial + regra.incremento * escalao;
    return Math.min(valor, regra.valorMaximo);
}

/* Espelha o critério de JornadaService.fecharJornada: desistentes no fundo,
   depois por pontuação desta jornada, e a mesma posição a quem empata. Usado
   para prever, numa jornada ainda aberta, a posição que cada equipa vai ficar
   quando fechar.

   `desistentes` é o conjunto de ids que já saíram da prova. Sem ele a prévia
   punha-as no meio da tabela e mostrava a toda a gente abaixo delas uma
   posição — e um valor — que não era o que o servidor ia cobrar. */
function calcularPosicoesPreview(resultados, desistentes = new Set()) {
    const saiu = (resultado) => desistentes.has(resultado.equipaId);
    const ordenados = resultados.slice()
        .sort((a, b) => (saiu(a) - saiu(b)) || (b.pontuacao - a.pontuacao));
    const posicoes = new Map();
    let posicaoAtual = 0;
    let anterior = null;
    ordenados.forEach((resultado, indice) => {
        // Nova posição quando muda a pontuação ou quando se passa das activas
        // para as desistentes: uma desistente nunca partilha posição com quem
        // ainda joga, mesmo com a mesma pontuação.
        if (anterior === null
                || resultado.pontuacao !== anterior.pontuacao
                || saiu(resultado) !== saiu(anterior)) {
            posicaoAtual = indice + 1;
        }
        posicoes.set(resultado.equipaId, posicaoAtual);
        anterior = resultado;
    });
    return posicoes;
}

/* ------------------------------------------------------------- carregar --- */

/* Qual a liga a abrir quando a página carrega.

   Enquanto não havia nenhuma, quem tinha uma liga só entrava sempre no mesmo
   ecrã vazio a dizer-lhe para escolher uma da lista ao lado — a única que lá
   estava. Guarda-se a última aberta porque quem gere duas ou três ligas passa
   os dias numa delas.

   O localStorage pode rebentar (janela privada, cookies bloqueados) e isto é
   uma comodidade, não uma funcionalidade: se falhar, abre-se a primeira. */
const LIGA_GUARDADA = "quota.liga-gerida";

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
    // Sem lembrança, a primeira de agora: uma época arquivada só se abre de propósito.
    estado.ligaId = (lembrada || estado.ligas.find((liga) => !liga.ligaSeguinteId) || estado.ligas[0]).id;
}

async function carregarLigas() {
    estado.ligas = await api("/api/ligas");
    escolherLigaInicial();
    desenharLigas();
}

async function carregarDetalhe() {
    if (!estado.ligaId) {
        // Só aqui se sabe que não há ligas: até lá está o esqueleto.
        Carregamento.pronto();
        $("#sem-liga").classList.remove("oculto");
        return;
    }
    estado.detalhe = await api(`/api/ligas/${estado.ligaId}`);
    // O histórico só existe quando a liga tem mais do que uma época.
    const ligaAberta = estado.detalhe.liga;
    estado.epocas = ligaAberta.ligaAnteriorId || ligaAberta.ligaSeguinteId
        ? await api(`/api/ligas/${estado.ligaId}/epocas`).catch(() => [])
        : [];

    const jornadas = estado.detalhe.jornadas;
    if (!jornadas.some((j) => j.id === estado.jornadaId)) {
        const aberta = jornadas.find((j) => j.estado !== "FECHADA");
        estado.jornadaId = aberta ? aberta.id : (jornadas.length ? jornadas[jornadas.length - 1].id : null);
    }

    // A regra de dívida é usada tanto na tab Jornadas (coluna de valor) como
    // na tab Dívidas, por isso carrega-se aqui, uma vez só. Sem regra
    // definida o pedido dá 404 — não é um erro, é o estado normal de uma
    // liga que ainda cobra tudo à mão.
    estado.regraDivida = await api(`/api/ligas/${estado.ligaId}/regra-divida`).catch(() => null);
    // O estado de cada cobrança depende da classificação de agora, por isso
    // vem do servidor e não da regra que acabámos de ler.
    estado.cobrancas = await api(`/api/ligas/${estado.ligaId}/cobrancas`).catch(() => []);

    desenharDetalhe();
}

/**
 * Um sítio só para "os dados mudaram": volta a ler o que o servidor sabe e
 * redesenha tudo.
 *
 * Toda a acção que muda alguma coisa chama isto, em vez de cada uma decidir
 * por si o que refrescar. Enquanto essa decisão era de cada handler, faltava
 * sempre um pedaço: o painel do desempate ficou com a ordem velha, e o
 * mostrador do pote não mexia depois de marcar um pagamento. Custa um ou dois
 * pedidos a mais por acção, e à escala desta aplicação isso não se nota.
 *
 * As dívidas só são lidas se a tab estiver aberta — são um pedido por equipa.
 */
async function recarregar() {
    await carregarLigas();
    await carregarDetalhe();
    await atualizarDividasSeAbertas();
}

/* -------------------------------------------------------------- desenho --- */

function desenharLigas() {
    const lista = $("#lista-ligas");

    // As épocas que já continuaram noutra vão para baixo, recolhidas: a lista
    // de cima é a das ligas de agora.
    const atuais = estado.ligas.filter((liga) => !liga.ligaSeguinteId);
    const arquivadas = estado.ligas.filter((liga) => liga.ligaSeguinteId);
    const gaveta = $("#epocas-arquivadas");
    gaveta.classList.toggle("oculto", !arquivadas.length);
    $("#lista-arquivadas").innerHTML = arquivadas.map(cartaoLiga).join("");
    if (arquivadas.some((liga) => liga.id === estado.ligaId)) {
        gaveta.open = true;
    }

    if (!atuais.length) {
        lista.innerHTML = `<li class="ajuda">Ainda não existem ligas.</li>`;
        return;
    }
    lista.innerHTML = atuais.map(cartaoLiga).join("");
}

function cartaoLiga(liga) {
    return `
        <li>
            <button class="cartao-liga ${liga.id === estado.ligaId ? "selecionado" : ""}" data-liga="${liga.id}">
                <strong>${texto(liga.nome)}</strong>
                <small>${liga.totalEquipas}/${liga.maxEquipas} equipas &middot; ${plural(liga.totalJornadas, "jornada", "jornadas")}</small>
                ${badgeEstado(liga.estado)}
            </button>
        </li>`;
}

function desenharDetalhe() {
    const detalhe = estado.detalhe;

    Carregamento.pronto();
    $("#sem-liga").classList.toggle("oculto", Boolean(detalhe));
    $("#detalhe-liga").classList.toggle("oculto", !detalhe);

    if (!detalhe) {
        return;
    }

    const liga = detalhe.liga;
    const desativada = liga.estado !== "ATIVA";

    desenharLogo(liga, desativada);

    $("#liga-titulo").textContent = liga.nome;
    $("#liga-badges").innerHTML = [
        badgeEstado(liga.estado),
        `<span class="badge">${liga.totalEquipas}/${liga.maxEquipas} equipas</span>`,
        `<span class="badge">${liga.equipasAtivas} ativas</span>`,
        `<span class="badge">${plural(liga.totalJornadas, "jornada", "jornadas")}</span>`
    ].join("");

    $("#btn-terminar").disabled = desativada;
    $("#btn-nova-epoca").classList.toggle("oculto", Boolean(liga.ligaSeguinteId));
    $("#btn-terminar").classList.toggle("oculto", Boolean(liga.ligaSeguinteId));
    if (estado.novaEpocaDe !== liga.id) {
        $("#painel-nova-epoca").classList.add("oculto");
    }
    desenharAvisoEpoca(liga);
    desenharEpocas();
    $("#btn-abrir-jornada").disabled = desativada;

    desenharPote(detalhe.pote);
    desenharParaTratar(detalhe);
    desenharClassificacao(detalhe.classificacao);
    Rivalidade.desenhar($("#painel-rivalidade"), {
        equipas: detalhe.classificacao.map((linha) => ({ chave: linha.equipaId, nome: linha.equipa })),
        url: (a, b) => `/api/ligas/${encodeURIComponent(liga.id)}/rivalidade?a=${encodeURIComponent(a)}&b=${encodeURIComponent(b)}`
    });
    desenharLinkPublico(detalhe);
    desenharEquipas(detalhe.equipas, desativada);
    desenharJornadas(detalhe.jornadas);
    desenharJornadaSelecionada();
}

/* O dinheiro da liga inteira: o que já foi lançado, o que o gestor deu por
   pago, e o que falta receber. Some-se numa liga que ainda não cobra nada —
   três zeros no cabeçalho não dizem nada a ninguém. */
function desenharPote(pote) {
    const mostrador = $("#mostrador-pote");
    const temDinheiro = Boolean(pote) && Number(pote.total) > 0;
    const jornadas = estado.detalhe ? estado.detalhe.jornadas : [];
    const ultima = jornadas.length ? jornadas[jornadas.length - 1] : null;

    // O placard aparece com dinheiro ou com jornadas: uma liga acabada de
    // criar não tem nada para mostrar aqui, e três zeros não dizem nada.
    mostrador.classList.toggle("oculto", !temDinheiro && !ultima);
    if (!temDinheiro && !ultima) {
        mostrador.innerHTML = "";
        return;
    }

    const dinheiro = !temDinheiro ? "" : `
        <div class="valor-pote">
            <span class="rotulo-pote">Total lançado</span>
            <strong class="numero">${formatoMoeda(pote.total)}</strong>
        </div>
        <div class="valor-pote pago">
            <span class="rotulo-pote">Pago</span>
            <strong class="numero">${formatoMoeda(pote.pago)}</strong>
        </div>
        <div class="valor-pote por-pagar">
            <span class="rotulo-pote">Dívidas</span>
            <strong class="numero">${formatoMoeda(pote.porPagar)}</strong>
            ${Number(pote.porPagar) > 0
                ? `<button class="botao-texto" type="button" data-ir-tab="dividas">ver quem deve</button>` : ""}
        </div>`;
    const jornada = !ultima ? "" : `
        <div class="valor-pote jornada-pote">
            <span class="rotulo-pote">Jornada</span>
            <strong class="numero">${ultima.numero}</strong>
            <span class="ajuda">${ultima.treino ? "treino" : "oficial"} &middot; ${nomeEstado(ultima.estado).toLowerCase()}</span>
        </div>`;
    mostrador.innerHTML = dinheiro + jornada;
}

/* ---------------------------------------------------------- para tratar --- */

/* "na jornada oficial 2", "no treino 3": os números recomeçam quando as
   oficiais arrancam, e "jornada 2" sozinho podia ser qualquer uma das duas. */
function naJornada(jornada) {
    return jornada.treino ? `no treino ${jornada.numero}` : `na jornada oficial ${jornada.numero}`;
}

/* O que está à espera do gestor, por ordem de pressa: resultados por meter,
   desempates por decidir, quem disse que pagou, equipas sem treinador
   ligado. Cada linha leva ao sítio onde se resolve. Sem nada, some. */
function desenharParaTratar(detalhe) {
    const caixa = $("#para-tratar");
    const ativas = detalhe.equipas.filter((e) => e.estado === "ATIVA");
    const itens = [];

    detalhe.jornadas.filter((j) => j.estado === "ABERTA").forEach((j) => {
        const comResultado = new Set(j.resultados.map((r) => r.equipaId));
        const faltam = ativas.filter((e) => !comResultado.has(e.id)).length;
        itens.push(faltam
            ? { texto: `Faltam ${plural(faltam, "resultado", "resultados")} ${naJornada(j)}`,
                acao: "Inserir resultados", attr: `data-tratar-jornada="${j.id}"`, forte: true }
            : { texto: `Resultados todos ${naJornada(j)}, falta fechá-la`,
                acao: "Fechar", attr: `data-tratar-jornada="${j.id}"`, forte: true });
    });
    detalhe.jornadas.filter((j) => j.estado === "DESEMPATE").forEach((j) => {
        itens.push({ texto: `Desempate por decidir ${naJornada(j)}`,
            acao: "Decidir", attr: `data-tratar-jornada="${j.id}"` });
    });
    const empates = prepararDesempateGeral(detalhe.classificacao).grupos.length;
    if (empates) {
        itens.push({ texto: `${plural(empates, "empate", "empates")} na classificação geral, hoje por nome`,
            acao: "Ordenar", attr: `data-tratar-desempate="1"` });
    }
    (detalhe.pagamentosAvisados || []).forEach((a) => {
        itens.push({ texto: `${texto(a.equipa)} diz que pagou ${formatoMoeda(a.valor)} (${dataCurta(a.desde)})`,
            acao: "Ver", attr: `data-tratar-divida="${a.equipaId}"` });
    });
    const semTreinador = ativas.filter((e) => e.conviteEstado && e.conviteEstado !== "LIGADA").length;
    if (semTreinador) {
        itens.push({ texto: `${plural(semTreinador, "equipa", "equipas")} sem treinador ligado`,
            acao: "Convidar", attr: `data-ir-tab="equipas"` });
    }

    caixa.classList.toggle("oculto", !itens.length);
    caixa.innerHTML = !itens.length ? "" : `
        <h3 class="titulo-seccao">Para tratar</h3>
        <ul>
            ${itens.map((i) => `
                <li>
                    <span>${i.texto}</span>
                    <button class="botao pequeno ${i.forte ? "primario" : ""}" type="button" ${i.attr}>${i.acao}</button>
                </li>`).join("")}
        </ul>`;
}

/* O logo é a identidade da liga (do gestor), mostrada aqui, no seu espaço.
   Numa liga desativada não se mexe — como em tudo o resto. A imagem leva
   alt="" porque quem a nomeia é o aria-label do botão que a contém. */
function desenharLogo(liga, desativada) {
    const alvo = $("#liga-logo");
    const remover = $("#btn-logo-remover");

    alvo.disabled = desativada;
    if (liga.temLogo) {
        alvo.innerHTML = `<img src="/api/ligas/${liga.id}/logo?v=${estado.logoV}" alt="">`;
        remover.classList.toggle("oculto", desativada);
    } else {
        alvo.innerHTML = EMBLEMA_LIGA;
        remover.classList.add("oculto");
    }
}

/* ------------------------------------------------------------ épocas --- */

/* Numa época que já continuou noutra: qual é a de agora, e que aqui ainda se
   marcam pagamentos (as dívidas ficam na época em que nasceram). */
function desenharAvisoEpoca(liga) {
    const aviso = $("#aviso-epoca");
    if (!liga.ligaSeguinteId) {
        aviso.classList.add("oculto");
        return;
    }
    const seguinte = estado.ligas.find((outra) => outra.id === liga.ligaSeguinteId);
    aviso.innerHTML = `Esta época já terminou e continua em
        <button type="button" class="botao-texto" data-liga="${liga.ligaSeguinteId}">${texto(seguinte ? seguinte.nome : "na época seguinte")}</button>.
        As dívidas desta época ficam aqui: é aqui que marcas o que for sendo pago.`;
    aviso.classList.remove("oculto");
}

function periodoDaEpoca(epoca) {
    const mes = (instante) => new Date(instante).toLocaleDateString("pt-PT", { month: "long", year: "numeric" });
    if (epoca.criadaEm && epoca.terminadaEm) {
        return `${mes(epoca.criadaEm)} a ${mes(epoca.terminadaEm)}`;
    }
    if (epoca.terminadaEm) {
        return `até ${mes(epoca.terminadaEm)}`;
    }
    return epoca.criadaEm ? `desde ${mes(epoca.criadaEm)}` : "";
}

/* O histórico: uma linha por época, a mais recente em cima, com quem ganhou,
   quem ficou em último e o que ainda está por receber. */
function desenharEpocas() {
    const painel = $("#painel-epocas");
    const epocas = estado.epocas || [];
    if (epocas.length < 2) {
        painel.classList.add("oculto");
        painel.innerHTML = "";
        return;
    }
    painel.innerHTML = `
        <h3 class="titulo-seccao">Épocas</h3>
        <ul class="lista-epocas">${epocas.map((epoca) => {
            const partes = [periodoDaEpoca(epoca), plural(epoca.jornadas, "jornada", "jornadas")];
            if (epoca.primeiro) {
                partes.push(`1.º ${texto(epoca.primeiro)}`);
            }
            if (epoca.ultimo) {
                partes.push(`último ${texto(epoca.ultimo)}`);
            }
            if (Number(epoca.porReceber) > 0) {
                partes.push(`por receber ${formatoMoeda(epoca.porReceber)}`);
            }
            const acao = epoca.ligaId === estado.ligaId
                ? `<span class="badge">Aberta</span>`
                : `<button class="botao pequeno" type="button" data-liga="${epoca.ligaId}">Abrir</button>`;
            return `
                <li>
                    <div>
                        <div class="epoca-numero">Época ${epoca.numero}${epoca.estado === "ATIVA" ? " &middot; a decorrer" : ""}</div>
                        <div class="epoca-nome">${texto(epoca.nome)}</div>
                        <div class="epoca-resumo">${partes.filter(Boolean).join(" &middot; ")}</div>
                    </div>
                    ${acao}
                </li>`;
        }).join("")}</ul>`;
    painel.classList.remove("oculto");
}

function abrirNovaEpoca() {
    const detalhe = estado.detalhe;
    const liga = detalhe.liga;
    const ativas = detalhe.equipas.filter((equipa) => equipa.estado === "ATIVA");
    const inscricao = estado.regraDivida ? Number(estado.regraDivida.valorInscricao) : 0;
    const painel = $("#painel-nova-epoca");
    estado.novaEpocaDe = liga.id;
    painel.innerHTML = `
        <h3 class="titulo-seccao">Começar a época seguinte</h3>
        <p class="ajuda">${liga.estado === "ATIVA" ? "Esta liga termina e fica guardada tal como está" : "Esta liga fica guardada tal como está"}:
            classificação, jornadas e dívidas por receber. A época nova começa sem jornadas, com as equipas
            que escolheres, os mesmos treinadores, a regra de dívida, os dados de pagamento, o logo e o link
            público.</p>
        <div class="formulario">
            <div>
                <label for="nova-epoca-nome">Nome da época nova</label>
                <input id="nova-epoca-nome" type="text" maxlength="120" required value="${texto(liga.nome)}">
            </div>
        </div>
        <p class="ajuda">Equipas que continuam${ativas.length ? "" : ": não há nenhuma ativa"}</p>
        <div class="equipas-que-continuam">${ativas.map((equipa) => `
            <label class="opcao"><input type="checkbox" name="continua" value="${equipa.id}" checked> ${texto(equipa.nome)}</label>`).join("")}
        </div>
        ${inscricao > 0 ? `
        <label class="opcao"><input id="nova-epoca-inscricao" type="checkbox" checked>
            Cobrar outra vez a inscrição (${formatoMoeda(inscricao)} a cada equipa)</label>` : ""}
        <div class="barra-acoes">
            <button type="submit" class="botao primario">Começar a época</button>
            <button type="button" class="botao" data-cancelar-epoca>Cancelar</button>
        </div>`;
    painel.classList.remove("oculto");
    $("#nova-epoca-nome").focus();
}

$("#btn-nova-epoca").addEventListener("click", abrirNovaEpoca);

$("#painel-nova-epoca").addEventListener("click", (evento) => {
    if (evento.target.closest("[data-cancelar-epoca]")) {
        estado.novaEpocaDe = null;
        $("#painel-nova-epoca").classList.add("oculto");
    }
});

$("#painel-nova-epoca").addEventListener("submit", (evento) => {
    evento.preventDefault();
    const painel = $("#painel-nova-epoca");
    const equipas = [...painel.querySelectorAll('input[name="continua"]:checked')].map((caixa) => caixa.value);
    if (!equipas.length) {
        mostrarErro("Escolhe pelo menos uma equipa para a época nova.");
        return;
    }
    const nome = $("#nova-epoca-nome").value.trim();
    const inscricao = $("#nova-epoca-inscricao");
    const termina = estado.detalhe.liga.estado === "ATIVA" ? " Esta liga termina, e não há forma de voltar atrás." : "";
    if (!confirm(`Começar "${nome}" com ${plural(equipas.length, "equipa", "equipas")}?${termina}`)) {
        return;
    }
    const botao = painel.querySelector('button[type="submit"]');
    botao.disabled = true;
    executar(async () => {
        try {
            const nova = await api(`/api/ligas/${estado.ligaId}/nova-epoca`, {
                method: "POST",
                body: JSON.stringify({ nome, equipas, cobrarInscricao: inscricao ? inscricao.checked : false })
            });
            estado.novaEpocaDe = null;
            estado.ligaId = nova.id;
            lembrarLiga(nova.id);
            estado.jornadaId = null;
            estado.equipaDividaId = null;
            estado.correcao = null;
            await recarregar();
            mostrarAlerta("Época nova começada. A anterior ficou em \"Épocas anteriores\", com as dívidas dela.", "sucesso");
        } finally {
            botao.disabled = false;
        }
    });
});

/* O link público da classificação: desligado, ou o endereço pronto a copiar
   com "Gerar novo" (o antigo deixa de servir) e "Desligar". Funciona também
   numa liga terminada: a classificação final é a que mais se partilha. */
function desenharLinkPublico(detalhe) {
    const painel = $("#painel-link-publico");
    const codigo = detalhe.codigoPublico;
    if (!codigo) {
        painel.innerHTML = `
            <h3 class="titulo-seccao">Partilhar a classificação</h3>
            <p class="ajuda">Um link para pôr no grupo da liga: quem o abre vê a classificação e as
                jornadas, sem conta. Não mostra dinheiro nem nomes de treinadores.</p>
            <div class="barra-acoes">
                <button class="botao pequeno" data-link-publico="gerar" type="button">Criar link</button>
            </div>`;
        return;
    }
    const url = `${location.origin}/l/${encodeURIComponent(codigo)}`;
    painel.innerHTML = `
        <h3 class="titulo-seccao">Partilhar a classificação</h3>
        <p class="ajuda">Quem tiver este link vê a classificação e as jornadas, sem conta. Se ele andar
            onde não devia, gera um novo: o antigo deixa de funcionar.</p>
        <div class="link-publico">
            <input id="link-publico-url" type="text" readonly value="${texto(url)}" aria-label="Link público">
            <button class="botao pequeno primario" data-link-publico="copiar" type="button">Copiar</button>
            <a class="botao pequeno" href="${texto(url)}" target="_blank" rel="noopener">Abrir</a>
            <button class="botao pequeno" data-link-publico="gerar" type="button">Gerar novo</button>
            <button class="botao pequeno perigo" data-link-publico="desligar" type="button">Desligar</button>
        </div>`;
}

$("#painel-link-publico").addEventListener("click", (evento) => {
    const botao = evento.target.closest("[data-link-publico]");
    if (!botao) {
        return;
    }
    const acao = botao.dataset.linkPublico;
    if (acao === "copiar") {
        const campo = $("#link-publico-url");
        campo.select();
        // A API do clipboard só existe em HTTPS (ou localhost); fora disso o
        // campo fica selecionado e chega um Ctrl+C.
        (navigator.clipboard ? navigator.clipboard.writeText(campo.value) : Promise.reject())
            .then(() => mostrarAlerta("Link copiado.", "sucesso"))
            .catch(() => mostrarAlerta("Seleciona o link e copia-o à mão.", "aviso"));
        return;
    }
    const temLink = Boolean(estado.detalhe && estado.detalhe.codigoPublico);
    if (acao === "gerar" && temLink
        && !confirm("Gerar um link novo? O link atual deixa de funcionar para quem já o tem.")) {
        return;
    }
    if (acao === "desligar"
        && !confirm("Desligar o link? Quem o tiver deixa de ver a classificação.")) {
        return;
    }
    botao.disabled = true;
    executar(async () => {
        try {
            await api(`/api/ligas/${estado.ligaId}/link-publico`, { method: acao === "gerar" ? "POST" : "DELETE" });
            await recarregar();
            mostrarAlerta(acao === "desligar" ? "Link desligado."
                : (temLink ? "Link novo criado. O antigo já não funciona." : "Link criado."), "sucesso");
        } finally {
            botao.disabled = false;
        }
    });
});

/* O cartão do jantar pede-se à parte, depois da tabela: é um extra, e a
   classificação não fica à espera de uma simulação. Se entretanto se mudou
   de liga, a resposta da anterior não se desenha. */
function desenharJantar() {
    const ligaId = estado.ligaId;
    api(`/api/ligas/${ligaId}/jantar`)
        .then((previsao) => {
            if (estado.ligaId === ligaId) {
                estado.jantar = previsao;
                $("#cartao-jantar").innerHTML = cartaoJantar(previsao, { gestor: !ligaSoDeLeitura() });
            }
        })
        .catch(() => { $("#cartao-jantar").innerHTML = ""; });
}

function desenharClassificacao(classificacao) {
    if (!classificacao.length) {
        $("#tabela-classificacao").innerHTML = `<p class="ajuda">Sem equipas para classificar.</p>`;
        $("#cartao-jantar").innerHTML = "";
        return;
    }

    // A tabela é a de classificacao.js, igual à do treinador e à pública. O
    // treinador vive dentro da célula da equipa; o estado só aparece em quem
    // desistiu.
    const liga = estado.detalhe.liga;
    const ativas = classificacao.filter((linha) => linha.estado !== "DESISTENTE").length;
    const zona = tamanhoZonaJantar(liga.zonaJantar, ativas);

    $("#tabela-classificacao").innerHTML = `
        <div class="barra-exportar">
            <button class="botao pequeno" data-exportar-png="geral" type="button">Exportar imagem</button>
        </div>
        ${tabelaClassificacao(classificacao, {
            zonaJantar: liga.zonaJantar,
            comTreinador: true,
            badgeDesistente: (linha) => badgeEstado(linha.estado),
            ligarEquipa: (linha) => `/equipa.html?vista=gestor&liga=${liga.id}&equipa=${linha.equipaId}`
        })}
        <div class="opcao-zona">
            <label for="liga-zona-jantar">Zona do jantar</label>
            <select id="liga-zona-jantar" ${liga.estado !== "ATIVA" ? "disabled" : ""}>
                <option value="3" ${liga.zonaJantar === 3 ? "selected" : ""}>Os 3 últimos</option>
                <option value="2" ${liga.zonaJantar === 2 ? "selected" : ""}>Os 2 últimos</option>
                <option value="0" ${liga.zonaJantar === 0 ? "selected" : ""}>Desligada</option>
            </select>
            ${liga.zonaJantar && !zona
                ? `<span class="ajuda">A barra aparece quando houver equipas que cheguem para o pódio e para ela.</span>` : ""}
        </div>
        <div class="opcao-zona">
            <label for="liga-jornadas-oficiais">Jornadas oficiais da época</label>
            <input id="liga-jornadas-oficiais" class="campo-jornadas" type="number" min="1" max="100" step="1"
                   inputmode="numeric" value="${liga.jornadasOficiais ?? ""}" placeholder="?"
                   ${liga.estado !== "ATIVA" ? "disabled" : ""}>
            <span class="ajuda">Para calcular quem está a caminho de pagar o jantar. Os 5 treinos não contam aqui.</span>
        </div>
        ${desenharDesempateGeral(classificacao)}`;
    desenharJantar();
}

/* ------------------------------------------------------ desempate geral --- */

/* Os grupos de equipas ativas empatadas em pontos na classificação geral —
   hoje desempatados por nome (ver ClassificacaoService.gruposEmpatados). A
   ordem dentro de cada grupo é a que o gestor está a montar; só é enviada ao
   servidor quando ele confirma, e fica a valer sempre que voltarem a empatar,
   não só agora. */
function prepararDesempateGeral(classificacao) {
    if (estado.desempateGeral && estado.desempateGeral.ligaId === estado.ligaId) {
        return estado.desempateGeral;
    }

    // Antes da primeira jornada fechada estão todas a 0 pontos: isso não é um
    // empate a decidir, é uma liga (ou uma época) que ainda não começou.
    const jaHaPontos = estado.detalhe && estado.detalhe.jornadas.some((jornada) => jornada.estado === "FECHADA");
    const porPontos = new Map();
    classificacao
        .filter((linha) => jaHaPontos && linha.estado === "ATIVA")
        .forEach((linha) => {
            if (!porPontos.has(linha.pontos)) {
                porPontos.set(linha.pontos, []);
            }
            porPontos.get(linha.pontos).push(linha);
        });

    const grupos = [...porPontos.entries()]
        .filter(([, linhas]) => linhas.length > 1)
        .sort((a, b) => b[0] - a[0])
        .map(([pontos, linhas]) => ({
            pontos,
            equipas: linhas.map((linha) => ({ id: linha.equipaId, nome: linha.equipa }))
        }));

    estado.desempateGeral = { ligaId: estado.ligaId, grupos };
    return estado.desempateGeral;
}

function desenharDesempateGeral(classificacao) {
    const desempate = prepararDesempateGeral(classificacao);
    if (!desempate.grupos.length) {
        return "";
    }

    const grupos = desempate.grupos.map((grupo, indiceGrupo) => `
        <div class="grupo-empate">
            <h4>${plural(grupo.equipas.length, "equipa", "equipas")} com ${grupo.pontos} ${grupo.pontos === 1 ? "ponto" : "pontos"}</h4>
            <ol class="ordem-empate">
                ${grupo.equipas.map((equipa, indice) => `
                    <li>
                        <span>${texto(equipa.nome)}</span>
                        <span class="mover-empate">
                            <button class="botao pequeno" title="Subir" aria-label="Subir ${texto(equipa.nome)}"
                                data-desempate-geral-mover="cima" data-desempate-geral-grupo="${indiceGrupo}"
                                data-desempate-geral-indice="${indice}" ${indice === 0 ? "disabled" : ""}>&uarr;</button>
                            <button class="botao pequeno" title="Descer" aria-label="Descer ${texto(equipa.nome)}"
                                data-desempate-geral-mover="baixo" data-desempate-geral-grupo="${indiceGrupo}"
                                data-desempate-geral-indice="${indice}"
                                ${indice === grupo.equipas.length - 1 ? "disabled" : ""}>&darr;</button>
                        </span>
                    </li>
                `).join("")}
            </ol>
        </div>
    `).join("");

    return `
        <div class="painel-desempate" id="desempate-geral">
            <h3 class="titulo-seccao">Desempate</h3>
            <p class="ajuda">
                Há equipas empatadas em pontos, hoje ordenadas por nome. Ordena-as aqui para
                fixar o critério — fica a valer sempre que voltarem a empatar, não só agora.
            </p>
            ${grupos}
            <div class="barra-acoes depois">
                <button class="botao primario" data-confirmar-desempate-geral="1">Confirmar desempate</button>
            </div>
        </div>`;
}

function desenharEquipas(equipas, desativada) {
    $("#form-equipa").querySelectorAll("input, button")
        .forEach((elemento) => { elemento.disabled = desativada; });
    // Vive fora do formulário, mas muda a liga como tudo o resto: numa liga
    // terminada fica desligado com os outros.
    $("#btn-convidar-todos").disabled = desativada;

    if (!equipas.length) {
        $("#tabela-equipas").innerHTML = `<p class="ajuda">Ainda não há equipas nesta liga.</p>`;
        return;
    }

    $("#tabela-equipas").innerHTML = `
        <table>
            <thead>
                <tr>
                    <th>Equipa</th>
                    <th>Treinador</th>
                    <th>Estado</th>
                    <th>Conta</th>
                    <th></th>
                </tr>
            </thead>
            <tbody>
                ${equipas.map((equipa) => `
                    <tr class="${equipa.estado === "DESISTENTE" ? "linha-desistente" : ""}">
                        <td>
                            <div class="nome-com-acao">
                                <strong>${texto(equipa.nome)}</strong>
                                <button class="botao pequeno" data-editar-equipa="${equipa.id}"
                                    data-nome-equipa="${texto(equipa.nome)}"
                                    ${desativada ? "disabled" : ""}>
                                    Editar
                                </button>
                            </div>
                        </td>
                        <td class="celula-treinador">
                            <div class="nome-com-acao">
                                <span>${texto(equipa.treinador)}</span>
                                <button class="botao pequeno" data-editar-treinador="${equipa.id}"
                                    data-nome-treinador="${texto(equipa.treinador)}"
                                    data-email-treinador="${texto(equipa.treinadorEmail || "")}"
                                    ${desativada ? "disabled" : ""}>
                                    Editar
                                </button>
                            </div>
                            <span class="ajuda email-treinador">${equipa.treinadorEmail ? texto(equipa.treinadorEmail) : "sem email"}</span>
                        </td>
                        <td>${badgeEstado(equipa.estado)}</td>
                        <td>${badgeConta(equipa)}</td>
                        <td class="numero">
                            <div class="acoes-linha">
                                ${acoesDaConta(equipa, desativada)}
                                <button class="botao pequeno perigo" data-desistencia="${equipa.id}"
                                    ${equipa.estado !== "ATIVA" || desativada ? "disabled" : ""}>
                                    Desistência
                                </button>
                            </div>
                        </td>
                    </tr>
                `).join("")}
            </tbody>
        </table>`;
}

/* O painel do convite em massa. Fica na página até a próxima acção o
   substituir: são links, e o gestor precisa deles à vista para os copiar. */
function desenharResultadoEmMassa(resultado) {
    const painel = $("#resultado-convites");
    if (!resultado) {
        painel.innerHTML = "";
        return;
    }

    const rotulos = {
        ENVIADO: "Enviado por email",
        SEM_EMAIL: "Sem email — entrega o link",
        LIMITE_ATINGIDO: "Já enviado as vezes que se permitem",
        FALHOU: "Não foi possível enviar — entrega o link",
        JA_TEM_CONTA: "Já tem conta",
        DESISTENTE: "Desistiu — não foi convidada"
    };

    painel.innerHTML = `
        <div class="lote-convites">
            <p class="ajuda">
                ${plural(resultado.convidadas, "equipa convidada", "equipas convidadas")},
                ${resultado.enviadas} por email.
            </p>
            <table>
                <thead><tr><th>Equipa</th><th>Treinador</th><th></th></tr></thead>
                <tbody>
                    ${resultado.equipas.map((linha) => `
                        <tr>
                            <td><strong>${texto(linha.equipa)}</strong></td>
                            <td>${texto(linha.treinador)}</td>
                            <td>${texto(rotulos[linha.estado] || linha.estado)}</td>
                        </tr>
                    `).join("")}
                </tbody>
            </table>
            <div class="barra-acoes depois">
                <button class="botao pequeno" data-copiar-convites="1">Copiar os links</button>
                <button class="botao pequeno" data-fechar-convites="1">Fechar</button>
            </div>
        </div>`;
}

/* Uma linha por equipa, pronta a colar no grupo. Só as que ficaram com convite:
   quem já tem conta não leva link nenhum. */
function textoDosConvites(resultado) {
    return resultado.equipas
        .filter((linha) => linha.link)
        .map((linha) => `${linha.equipa} (${linha.treinador}): ${linha.link}`)
        .join("\n");
}

/* O link vai sempre na mensagem, tenha o email saído ou não: é a rede de
   segurança para quando o envio falha ou não há para onde enviar. */
function mensagemDoConvite(convite, copiado) {
    const link = copiado ? `Link copiado: ${convite.link}` : `Link: ${convite.link}`;

    if (convite.envio === "ENVIADO") {
        return `Convite enviado para ${convite.enviadoPara}. ${link}`;
    }
    if (convite.envio === "FALHOU") {
        return `Não foi possível enviar o email. Entrega tu o link. ${link}`;
    }
    if (convite.envio === "LIMITE_ATINGIDO") {
        return `Este convite já foi enviado por email as vezes que se permitem. ${link}`;
    }
    return `Este treinador não tem email. Envia-lhe tu o link. ${link}`;
}

/* O estado da conta do treinador de uma equipa. Vem do servidor já decidido
   (EquipaDto.deParaGestor) para o botão não ter de o adivinhar a partir de
   meia dúzia de campos soltos. */
function badgeConta(equipa) {
    if (equipa.conviteEstado === "LIGADA") {
        return `<span class="badge verde">Ligada</span>`;
    }
    if (equipa.conviteEstado === "PENDENTE") {
        const ate = equipa.conviteExpiraEm
            ? ` title="Válido até ${new Date(equipa.conviteExpiraEm).toLocaleDateString("pt-PT")}"`
            : "";
        return `<span class="badge amarelo"${ate}>Convite pendente</span>`;
    }
    return `<span class="ajuda">Sem convite</span>`;
}

/* Convidar e copiar o link são o mesmo botão porque são o mesmo pedido: o
   servidor devolve o convite que já exista em vez de emitir um segundo. */
function acoesDaConta(equipa, desativada) {
    if (equipa.conviteEstado === "LIGADA") {
        return `<button class="botao pequeno" data-desligar-conta="${equipa.id}"
                    ${desativada ? "disabled" : ""}>Desligar conta</button>`;
    }

    const jaConvidado = equipa.conviteEstado === "PENDENTE";
    const rotulo = jaConvidado
        ? (equipa.treinadorEmail ? "Reenviar convite" : "Copiar link")
        : "Convidar treinador";
    const convidar = `<button class="botao pequeno" data-convidar-treinador="${equipa.id}"
            ${desativada ? "disabled" : ""}>${rotulo}</button>`;

    if (!jaConvidado) {
        return convidar;
    }
    return `${convidar}
        <button class="botao pequeno perigo" data-revogar-convite="${equipa.conviteId}"
            data-equipa-convite="${equipa.id}" ${desativada ? "disabled" : ""}>
            Revogar
        </button>`;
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
        painel.innerHTML = `<p class="ajuda">Escolhe uma jornada para gerir os resultados.</p>`;
        return;
    }

    const fechada = jornada.estado === "FECHADA";
    const emDesempate = jornada.estado === "DESEMPATE";
    // O servidor só deixa reabrir a última jornada da liga, e só antes de
    // qualquer dinheiro sair dela (bloco de dívida ou cobrança de período já
    // fechados) — ver JornadaService.reabrirJornada. Aqui só se sabe a parte
    // da ordem; a outra dá-se pela mensagem de erro, se for o caso.
    const eAUltima = estado.detalhe.jornadas.length
        && estado.detalhe.jornadas[estado.detalhe.jornadas.length - 1].id === jornada.id;
    // Em desempate as posições já estão atribuídas (partilhadas pelos
    // empatados) e as pontuações estão trancadas, tal como numa jornada
    // fechada — o servidor recusa alterá-las até o empate ficar desfeito.
    const bloqueada = fechada || emDesempate;
    const emCorrecao = fechada && estado.correcao !== null && estado.correcao.jornadaId === jornada.id;
    const correcao = emCorrecao ? prepararCorrecao(jornada) : null;
    const pontosPorEquipa = new Map(jornada.resultados.map((r) => [r.equipaId, r]));
    // A coluna de valor usa a posição desta jornada em concreto (a que o
    // backend soma às restantes do bloco quando este fechar), não a
    // classificação geral acumulada da liga. Fechada, usa a posição já
    // atribuída; aberta, prevê a posição a partir das pontuações inseridas.
    const desistentes = new Set(estado.detalhe.equipas
        .filter((equipa) => equipa.estado !== "ATIVA")
        .map((equipa) => equipa.id));
    const posicaoPreviaPorEquipa = bloqueada
        ? null
        : calcularPosicoesPreview(jornada.resultados, desistentes);
    const regra = estado.regraDivida;

    // Uma jornada de treino numa liga que não cobra treinos não pesa em bloco
    // nenhum: a coluna do valor fica vazia em vez de anunciar uma cobrança que
    // não vai acontecer.
    const cobraEsta = Boolean(regra) && (regra.cobraTreino || !jornada.treino);

    // A posição desta equipa nesta jornada: a atribuída, se já fechou; a
    // prevista pelas pontuações inseridas, se ainda está aberta.
    const posicaoDaJornadaDe = (equipa) => {
        const resultado = pontosPorEquipa.get(equipa.id);
        if (emCorrecao) {
            return correcao.posicoes.get(equipa.id) ?? null;
        }
        return bloqueada
            ? (resultado && resultado.posicao ? resultado.posicao : null)
            : (posicaoPreviaPorEquipa.get(equipa.id) ?? null);
    };

    // Quem fica em último nesta jornada, entre quem paga — precisa de ser
    // calculado aqui e não dentro de valorDaPosicao porque depende de todas
    // as equipas ativas desta jornada, não só da posição de uma.
    //
    // Fica a null (e ninguém leva o valor do último) em dois casos, porque
    // em qualquer deles a resposta ainda não existe e anunciá-la era mostrar
    // ao gestor uma cobrança que não vai acontecer:
    //  * empate no fundo — a posição é partilhada, e só o desempate decide
    //    quem lá fica mesmo; mostrá-la aos dois cobrava a ambos;
    //  * jornada aberta com pontuações a faltar — o último dos já inseridos
    //    não é o último de nada, e o valor saltava de equipa em equipa a
    //    cada pontuação que entrasse.
    const equipasQuePagam = estado.detalhe.equipas.filter((equipa) => equipa.estado === "ATIVA");
    const posicoesAtivas = equipasQuePagam.map(posicaoDaJornadaDe).filter((posicao) => posicao !== null);
    const maiorPosicao = posicoesAtivas.length ? Math.max(...posicoesAtivas) : null;
    const ultimaPosicaoDefinida = maiorPosicao !== null
        && posicoesAtivas.filter((posicao) => posicao === maiorPosicao).length === 1
        && (bloqueada || posicoesAtivas.length === equipasQuePagam.length);
    const ultimaPosicao = ultimaPosicaoDefinida ? maiorPosicao : null;

    const linhas = estado.detalhe.equipas
        .filter((equipa) => equipa.estado === "ATIVA" || pontosPorEquipa.has(equipa.id))
        .slice()
        .sort((a, b) => {
            // Com posições atribuídas, ordena por elas. Aberta, pelas pontuações
            // já inseridas, como prévia de como fecharia se fechasse agora.
            if (emCorrecao) {
                const pa = correcao.posicoes.get(a.id) ?? Infinity;
                const pb = correcao.posicoes.get(b.id) ?? Infinity;
                return (pa - pb) || a.nome.localeCompare(b.nome, "pt");
            }
            const ra = pontosPorEquipa.get(a.id);
            const rb = pontosPorEquipa.get(b.id);
            const va = bloqueada ? (ra && ra.posicao ? ra.posicao : Infinity) : (ra ? -ra.pontuacao : Infinity);
            const vb = bloqueada ? (rb && rb.posicao ? rb.posicao : Infinity) : (rb ? -rb.pontuacao : Infinity);
            // Entre duas equipas ainda sem resultado, va - vb dá Infinity menos
            // Infinity, que é NaN. Um comparador que devolve NaN deixa a ordem
            // por conta do motor, e era isso que baralhava a lista numa jornada
            // acabada de abrir. NaN é falso, portanto o nome decide.
            return (va - vb) || a.nome.localeCompare(b.nome, "pt");
        })
        .map((equipa) => {
            const resultado = pontosPorEquipa.get(equipa.id);
            const podeEditar = !bloqueada && equipa.estado === "ATIVA";
            const posicaoDaJornada = posicaoDaJornadaDe(equipa);
            const valorDesta = (cobraEsta && equipa.estado === "ATIVA" && posicaoDaJornada)
                ? valorDaPosicao(regra, posicaoDaJornada, ultimaPosicao)
                : null;
            const valor = valorDesta === null ? "&ndash;" : formatoMoeda(valorDesta);
            return `
                <tr>
                    <td class="posicao">${posicaoDaJornada
                        ? (bloqueada
                            ? posicaoDaJornada
                            : `<span class="previa" title="Posição se a jornada fechasse agora">${posicaoDaJornada}</span>`)
                        : "&ndash;"}</td>
                    <td><strong>${texto(equipa.nome)}</strong></td>
                    <td class="numero">
                        ${podeEditar
                            ? `<input type="number" min="0" step="1"
                                   value="${texto(valorPorGravarDe(equipa.id) ?? (resultado ? resultado.pontuacao : ""))}"
                                   data-pontuacao="${equipa.id}" placeholder="0">`
                            : (emCorrecao && resultado)
                                ? `<input type="number" min="0" step="1" value="${texto(correcao.pontos.get(equipa.id))}"
                                       data-correcao-pontos="${equipa.id}"
                                       aria-label="Pontuação corrigida de ${texto(equipa.nome)}">
                                   ${String(correcao.pontos.get(equipa.id)) !== String(resultado.pontuacao)
                                       ? `<small class="previa">era ${resultado.pontuacao}</small>` : ""}`
                                : (resultado ? resultado.pontuacao : "&ndash;")}
                    </td>
                    <td class="numero">${emCorrecao ? "&ndash;" : valor}</td>
                    <td class="numero">
                        ${podeEditar
                            ? `<span class="estado-gravacao${valorPorGravarDe(equipa.id) === null ? "" : " pendente"}"
                                   data-estado-gravacao="${equipa.id}" aria-live="polite">${valorPorGravarDe(equipa.id) === null ? "" : "Por guardar"}</span>`
                            : ""}
                    </td>
                </tr>`;
        }).join("");

    let estadoDaJornada;
    if (emDesempate) {
        estadoDaJornada = "Jornada por fechar: há equipas empatadas. Ordena-as abaixo para desfazer o empate.";
    } else if (emCorrecao) {
        estadoDaJornada = "A corrigir: muda as pontuações erradas e guarda. As posições recalculam-se, e se esta jornada já tiver sido cobrada a diferença entra na dívida de cada equipa como um acerto.";
    } else if (fechada) {
        estadoDaJornada = "Jornada fechada — posições atribuídas por pontuação.";
    } else {
        estadoDaJornada = "Insere a pontuação de cada equipa ativa: grava sozinha enquanto escreves. Fecha a jornada no fim.";
    }

    painel.innerHTML = `
        <div class="titulo-com-acao">
            <h3>Jornada ${jornada.numero} ${badgeEstado(jornada.estado)} ${badgeEstado(jornada.tipo)}</h3>
            ${jornada.resultados.length && !estado.correcao
                ? `<button class="botao pequeno" data-exportar-png="jornada" type="button">Exportar imagem</button>` : ""}
        </div>
        <p class="ajuda">${estadoDaJornada}</p>
        <p class="ajuda">${!regra
            ? "Sem regra de dívida definida nesta liga: os blocos são cobrados à mão."
            : cobraEsta
                ? "A coluna Valor é o que esta jornada pesa no bloco, segundo a regra da liga. Quando o bloco fechar, soma-se ao valor das outras jornadas que o compõem."
                : "Esta jornada é de treino e a regra da liga não cobra jornadas de treino: não pesa em bloco nenhum."}</p>
        <div class="tabela-rolavel">
            <table>
                <thead>
                    <tr>
                        <th class="posicao">Pos</th>
                        <th>Equipa</th>
                        <th class="numero">Pontos</th>
                        <th class="numero">Valor</th>
                        <th></th>
                    </tr>
                </thead>
                <tbody>${linhas || `<tr><td colspan="5" class="ajuda">Sem equipas ativas.</td></tr>`}</tbody>
            </table>
        </div>
        ${emDesempate ? desenharDesempate(jornada) : ""}
        ${emCorrecao ? desenharCorrecao(jornada, correcao) : ""}
        ${bloqueada ? "" : `
            <div class="barra-acoes depois">
                <button class="botao primario" data-fechar="${jornada.id}"
                    ${jornada.resultados.length ? "" : "disabled"}>Fechar jornada</button>
                <span class="ajuda">Se ficarem equipas empatadas, a jornada espera pelo desempate antes de fechar.</span>
            </div>`}
        ${fechada && !emCorrecao && !ligaSoDeLeitura() ? `
            <div class="barra-acoes depois">
                <button class="botao" data-corrigir="${jornada.id}">Corrigir pontuações</button>
                ${eAUltima ? `<button class="botao" data-reabrir="${jornada.id}">Reabrir jornada</button>` : ""}
                <span class="ajuda">Corrigir serve para qualquer jornada fechada, mesmo já cobrada: o dinheiro é acertado sozinho.${eAUltima ? " Reabrir só funciona enquanto o dinheiro desta jornada ainda não tiver saído." : ""}</span>
            </div>` : ""}
        ${desenharHistoricoCorrecoes(jornada)}
        ${fechada ? `<section class="bocas" id="bocas-jornada"></section>` : ""}`;
    // A conversa da jornada (bocas.js): só nas fechadas.
    if (fechada) {
        Bocas.desenhar($("#bocas-jornada"), estado.detalhe.liga.id, jornada.id);
    }
}

/* ------------------------------------------------------------ desempate --- */

/* Os grupos de equipas que ficaram com a mesma pontuação, do melhor para o
   pior. A ordem dentro de cada grupo é a que o gestor está a montar; só é
   enviada ao servidor quando ele confirma. */
function prepararDesempate(jornada) {
    if (estado.desempate && estado.desempate.jornadaId === jornada.id) {
        return estado.desempate;
    }

    const porPontuacao = new Map();
    jornada.resultados.forEach((resultado) => {
        if (!porPontuacao.has(resultado.pontuacao)) {
            porPontuacao.set(resultado.pontuacao, []);
        }
        porPontuacao.get(resultado.pontuacao).push(resultado);
    });

    const grupos = [...porPontuacao.entries()]
        .filter(([, resultados]) => resultados.length > 1)
        .sort((a, b) => b[0] - a[0])
        .map(([pontuacao, resultados]) => ({
            pontuacao,
            equipas: resultados.map((r) => ({ id: r.equipaId, nome: r.equipa }))
        }));

    estado.desempate = { jornadaId: jornada.id, grupos };
    return estado.desempate;
}

function desenharDesempate(jornada) {
    const desempate = prepararDesempate(jornada);

    const grupos = desempate.grupos.map((grupo, indiceGrupo) => `
        <div class="grupo-empate">
            <h4>${plural(grupo.equipas.length, "equipa", "equipas")} com ${grupo.pontuacao} ${grupo.pontuacao === 1 ? "ponto" : "pontos"}</h4>
            <ol class="ordem-empate">
                ${grupo.equipas.map((equipa, indice) => `
                    <li>
                        <span>${texto(equipa.nome)}</span>
                        <span class="mover-empate">
                            <button class="botao pequeno" title="Subir" aria-label="Subir ${texto(equipa.nome)}"
                                data-desempate-mover="cima" data-desempate-grupo="${indiceGrupo}"
                                data-desempate-indice="${indice}" ${indice === 0 ? "disabled" : ""}>&uarr;</button>
                            <button class="botao pequeno" title="Descer" aria-label="Descer ${texto(equipa.nome)}"
                                data-desempate-mover="baixo" data-desempate-grupo="${indiceGrupo}"
                                data-desempate-indice="${indice}"
                                ${indice === grupo.equipas.length - 1 ? "disabled" : ""}>&darr;</button>
                        </span>
                    </li>
                `).join("")}
            </ol>
        </div>
    `).join("");

    return `
        <div class="painel-desempate">
            <h3 class="titulo-seccao">Desempate</h3>
            <p class="ajuda">
                A ordem que deixares aqui é a que fica na tabela, de cima para baixo. Só depois
                de confirmares é que a jornada fecha e conta para o bloco de dívida.
            </p>
            ${grupos}
            <div class="barra-acoes depois">
                <button class="botao primario" data-confirmar-desempate="${jornada.id}">Confirmar desempate</button>
            </div>
        </div>`;
}

/* ------------------------------------------------------------ correção --- */

/* Em que pé está a correção da jornada: as pontuações que o gestor já escreveu
   (por omissão, as de agora), as posições que dariam, e os grupos de equipas
   que essas pontuações deixam empatadas.

   A ordem de cada grupo sobrevive a redesenhos enquanto o grupo tiver as
   mesmas equipas; muda uma pontuação e o grupo muda, a ordem recomeça pela
   posição que cada equipa tinha. A mesma ideia do desempate ao fechar: o
   servidor recusa uma correção que deixe empates por desfazer. */
function prepararCorrecao(jornada) {
    const correcao = estado.correcao;
    if (!correcao.pontos) {
        correcao.pontos = new Map(jornada.resultados.map((r) => [r.equipaId, String(r.pontuacao)]));
        correcao.ordens = new Map();
    }

    const desistentes = new Set(estado.detalhe.equipas
        .filter((equipa) => equipa.estado !== "ATIVA")
        .map((equipa) => equipa.id));
    const posicaoAntiga = new Map(jornada.resultados.map((r) => [r.equipaId, r.posicao]));
    const corrigidos = jornada.resultados.map((r) => ({
        equipaId: r.equipaId,
        equipa: r.equipa,
        pontuacao: Number(correcao.pontos.get(r.equipaId))
    }));
    const valida = corrigidos.every((r) => Number.isInteger(r.pontuacao) && r.pontuacao >= 0);

    const porPontuacao = new Map();
    corrigidos.filter((r) => !desistentes.has(r.equipaId)).forEach((r) => {
        if (!porPontuacao.has(r.pontuacao)) {
            porPontuacao.set(r.pontuacao, []);
        }
        porPontuacao.get(r.pontuacao).push(r);
    });
    const ordensAntes = correcao.ordens;
    correcao.ordens = new Map();
    const grupos = valida ? [...porPontuacao.entries()]
        .filter(([, membros]) => membros.length > 1)
        .sort((a, b) => b[0] - a[0])
        .map(([pontuacao, membros]) => {
            const chave = membros.map((r) => r.equipaId).sort().join(",");
            const ordem = ordensAntes.get(chave)
                || membros.slice()
                    .sort((a, b) => posicaoAntiga.get(a.equipaId) - posicaoAntiga.get(b.equipaId))
                    .map((r) => ({ id: r.equipaId, nome: r.equipa }));
            correcao.ordens.set(chave, ordem);
            return { chave, pontuacao, equipas: ordem };
        }) : [];

    // As posições como o servidor as vai dar: a prévia de sempre, e dentro de
    // cada empate a ordem que o gestor montou.
    const posicoes = valida ? calcularPosicoesPreview(corrigidos, desistentes) : new Map();
    grupos.forEach((grupo) => {
        const base = posicoes.get(grupo.equipas[0].id);
        grupo.equipas.forEach((equipa, indice) => posicoes.set(equipa.id, base + indice));
    });

    const mudadas = jornada.resultados
        .filter((r) => String(r.pontuacao) !== String(correcao.pontos.get(r.equipaId)));

    correcao.grupos = grupos;
    correcao.posicoes = posicoes;
    correcao.valida = valida;
    correcao.mudadas = mudadas;
    return correcao;
}

function desenharCorrecao(jornada, correcao) {
    const grupos = correcao.grupos.map((grupo, indiceGrupo) => `
        <div class="grupo-empate">
            <h4>${plural(grupo.equipas.length, "equipa", "equipas")} com ${grupo.pontuacao} ${grupo.pontuacao === 1 ? "ponto" : "pontos"}</h4>
            <ol class="ordem-empate">
                ${grupo.equipas.map((equipa, indice) => `
                    <li>
                        <span>${texto(equipa.nome)}</span>
                        <span class="mover-empate">
                            <button class="botao pequeno" title="Subir" aria-label="Subir ${texto(equipa.nome)}"
                                data-correcao-mover="cima" data-correcao-grupo="${indiceGrupo}"
                                data-correcao-indice="${indice}" ${indice === 0 ? "disabled" : ""}>&uarr;</button>
                            <button class="botao pequeno" title="Descer" aria-label="Descer ${texto(equipa.nome)}"
                                data-correcao-mover="baixo" data-correcao-grupo="${indiceGrupo}"
                                data-correcao-indice="${indice}"
                                ${indice === grupo.equipas.length - 1 ? "disabled" : ""}>&darr;</button>
                        </span>
                    </li>
                `).join("")}
            </ol>
        </div>
    `).join("");

    const resumo = !correcao.valida
        ? "Há uma pontuação vazia ou inválida: só números inteiros, de zero para cima."
        : correcao.mudadas.length
            ? `${plural(correcao.mudadas.length, "pontuação muda", "pontuações mudam")}.`
            : "Ainda não mudaste nenhuma pontuação.";

    // Sem nenhuma pontuação mudada, um empate que lá esteja já foi desfeito
    // quando a jornada fechou: mostrá-lo outra vez era pedir uma decisão que
    // já está tomada. Aparece assim que alguma pontuação mudar.
    return `
        ${correcao.grupos.length && correcao.mudadas.length ? `
            <div class="painel-desempate">
                <h3 class="titulo-seccao">Desempate</h3>
                <p class="ajuda">Com as pontuações corrigidas ficam equipas empatadas. A ordem que deixares aqui é a que fica na tabela, de cima para baixo.</p>
                ${grupos}
            </div>` : ""}
        <div class="barra-acoes depois">
            <button class="botao primario" data-guardar-correcao="${jornada.id}">Guardar correção</button>
            <button class="botao" data-cancelar-correcao="1">Cancelar</button>
            <span class="ajuda">${resumo}</span>
        </div>`;
}

/* O que já foi corrigido nesta jornada, do mais recente para o mais antigo.
   O detalhe em euros (acertos e avisos) só chega do servidor na vista do
   gestor; a do treinador traz só as pontuações que mudaram.
   Fica sempre à vista: é a explicação de uma posição ou de um acerto que
   deixou de bater com o que alguém se lembrava. */
function desenharHistoricoCorrecoes(jornada) {
    if (!jornada.correcoes || !jornada.correcoes.length) {
        return "";
    }
    const linhas = jornada.correcoes.slice().reverse().map((correcao) => `
        <li>
            <small>${new Date(correcao.feitaEm).toLocaleString("pt-PT", { dateStyle: "short", timeStyle: "short" })}</small>
            <p class="texto-correcao">${texto(correcao.descricao)}</p>
            ${correcao.detalheGestor ? `<p class="texto-correcao">${texto(correcao.detalheGestor)}</p>` : ""}
        </li>`).join("");
    return `
        <div class="historico-correcoes">
            <h4 class="titulo-seccao">Correções</h4>
            <ol>${linhas}</ol>
        </div>`;
}

/* -------------------------------------------------------------- dívidas --- */

/* Carregada só quando o separador abre: a dívida de cada equipa vive no seu
   próprio recurso (DividaController), não no detalhe da liga. A regra em si
   (estado.regraDivida) já vem de carregarDetalhe(), partilhada com a tab
   Jornadas. */
async function carregarDividas() {
    if (!estado.ligaId || !estado.detalhe) {
        return;
    }

    const equipas = estado.detalhe.equipas;
    const dividas = await Promise.all(
        equipas.map((equipa) => api(`/api/ligas/${estado.ligaId}/equipas/${equipa.id}/divida`))
    );
    estado.dividas = new Map(equipas.map((equipa, i) => [equipa.id, dividas[i]]));

    if (!equipas.some((equipa) => equipa.id === estado.equipaDividaId)) {
        const ordenadas = ordemDasDividas(equipas);
        estado.equipaDividaId = ordenadas.length ? ordenadas[0].id : null;
    }

    desenharRegraDivida();
    desenharListaEquipasDivida();
    desenharDetalheDivida();
}

/* Recarrega as dívidas só se o separador estiver aberto — para não gastar
   pedidos a mais sempre que uma equipa é criada ou uma jornada fecha. */
async function atualizarDividasSeAbertas() {
    if (estado.tab === "dividas") {
        await carregarDividas();
    }
}

function desenharRegraDivida() {
    const r = estado.regraDivida;
    $("#regra-divida-ajuda").textContent = r
        ? "Os blocos de período fecham sozinhos quando a jornada certa fecha; a inscrição é cobrada ao adicionar a equipa."
        : "Sem regra definida: os blocos e a inscrição são cobrados à mão.";
    $("#regra-inscricao").value = r ? r.valorInscricao : "";
    $("#regra-inicial").value = r ? r.valorInicial : "";
    $("#regra-incremento").value = r ? r.incremento : "";
    $("#regra-escalao").value = r ? r.equipasPorEscalao : "";
    $("#regra-maximo").value = r ? r.valorMaximo : "";
    $("#regra-ultimo-manual").value = r && r.valorUltimoManual != null ? r.valorUltimoManual : "";
    $("#regra-jornadas").value = r ? r.jornadasPorBloco : "";
    $("#regra-escala").value = r ? r.escala : "FORMULA";
    $("#regra-tabela").value = r && r.tabela ? r.tabela : "";
    // Sem regra ainda, o que faz sentido é o que a aplicação sempre fez.
    $("#regra-cobra-treino").checked = r ? r.cobraTreino : true;
    $("#liga-pontos-treino").checked = estado.detalhe
        ? estado.detalhe.liga.pontosTreinoContam
        : true;
    desenharAvisos();
    mostrarCamposDaEscala();
    desenharCobrancas();
}

/* O interruptor e o lembrete. O lembrete continua a funcionar numa liga
   terminada (as dívidas não terminam com ela); o interruptor não, porque numa
   liga terminada já não sai bloco nenhum. */
function desenharAvisos() {
    const liga = estado.detalhe ? estado.detalhe.liga : null;
    const caixa = $("#liga-avisos-email");
    caixa.checked = Boolean(liga && liga.avisosEmail);
    caixa.disabled = !liga || liga.estado !== "ATIVA";

    const ultimo = liga && liga.ultimoLembreteEm ? new Date(liga.ultimoLembreteEm) : null;
    $("#ajuda-lembrete").textContent = ultimo
        ? `Último lembrete: ${ultimo.toLocaleString("pt-PT", { dateStyle: "short", timeStyle: "short" })}. Uma vez por dia.`
        : "Um email a cada treinador com alguma coisa por pagar. Uma vez por dia.";
    // Os dados de pagamento, a não ser que o gestor esteja a meio de os
    // escrever: um recarregar por outra razão não lhe pode apagar o que tem
    // no campo.
    const formPagamento = $("#form-pagamento");
    if (!formPagamento.contains(document.activeElement) && estado.pagamentoDaLiga !== (liga && liga.id)) {
        const pagamento = liga && liga.pagamento;
        $("#pagamento-iban").value = pagamento && pagamento.iban ? pagamento.iban : "";
        $("#pagamento-mbway").value = pagamento && pagamento.mbway ? pagamento.mbway : "";
        $("#pagamento-nota").value = pagamento && pagamento.nota ? pagamento.nota : "";
        estado.pagamentoDaLiga = liga && liga.id;
    }
    if (estado.lembreteDaLiga !== (liga && liga.id)) {
        $("#resultado-lembrete").innerHTML = "";
    }
}

/* As cobranças de época e o que falta a cada uma. A que estiver travada por um
   empate mostra as equipas a ordenar aqui mesmo: é o único sítio em que a
   classificação geral decide dinheiro, e por isso o único em que se desempata. */
function desenharCobrancas() {
    const lista = $("#lista-cobrancas");
    const cobrancas = estado.cobrancas || [];

    if (!cobrancas.length) {
        lista.innerHTML = `<p class="ajuda">Sem cobranças de época nesta liga.</p>`;
        return;
    }

    lista.innerHTML = cobrancas.map((cobranca) => `
        <div class="cartao-cobranca">
            <div class="cabecalho-cobranca">
                <span>
                    <strong>${texto(cobranca.nome)}</strong>
                    &middot; jornada oficial ${cobranca.jornadaOficial}
                </span>
                ${badgeCobranca(cobranca.estado)}
                ${cobranca.estado === "COBRADA" ? "" : `
                    <button class="botao pequeno perigo" data-remover-cobranca="${texto(cobranca.nome)}">
                        Remover
                    </button>`}
            </div>
            ${cobranca.estado === "A_ESPERA_DE_DESEMPATE" ? desenharEmpates(cobranca) : ""}
        </div>
    `).join("");
}

function badgeCobranca(estadoCobranca) {
    if (estadoCobranca === "COBRADA") {
        return `<span class="badge verde">Cobrada</span>`;
    }
    if (estadoCobranca === "A_ESPERA_DE_DESEMPATE") {
        return `<span class="badge amarelo">À espera de desempate</span>`;
    }
    return `<span class="badge">Por cobrar</span>`;
}

/* A mesma mecânica do desempate de uma jornada: setas para ordenar, e uma lista
   só que o servidor volta a arrumar por pontos. */
function desenharEmpates(cobranca) {
    return `
        <p class="ajuda">
            Estas equipas estão empatadas e pagariam valores diferentes. Ordena-as e a
            cobrança segue.
        </p>
        ${cobranca.empates.map((empate) => `
            <table>
                <thead><tr><th>${empate.pontos} pontos</th><th>Lugar</th><th></th></tr></thead>
                <tbody>
                    ${empate.equipas.map((equipa, indice) => `
                        <tr>
                            <td>${texto(equipa.equipa)}</td>
                            <td class="numero">${equipa.posicao}º</td>
                            <td class="numero">
                                <button class="botao pequeno" data-cobranca-mover="${cobranca.id}"
                                    data-equipa="${equipa.equipaId}" data-sentido="-1"
                                    ${indice === 0 ? "disabled" : ""}>↑</button>
                                <button class="botao pequeno" data-cobranca-mover="${cobranca.id}"
                                    data-equipa="${equipa.equipaId}" data-sentido="1"
                                    ${indice === empate.equipas.length - 1 ? "disabled" : ""}>↓</button>
                            </td>
                        </tr>
                    `).join("")}
                </tbody>
            </table>
        `).join("")}
        <button class="botao pequeno primario" data-cobranca-confirmar="${cobranca.id}">
            Confirmar ordem e cobrar
        </button>`;
}

/* A fórmula e a tabela são maneiras alternativas de dizer a mesma coisa, e ver
   as duas ao mesmo tempo só faz duvidar de qual é que manda. */
function mostrarCamposDaEscala() {
    const porTabela = $("#regra-escala").value === "TABELA";
    document.querySelectorAll(".campo-formula")
        .forEach((campo) => campo.classList.toggle("oculto", porTabela));
    document.querySelectorAll(".campo-tabela")
        .forEach((campo) => campo.classList.toggle("oculto", !porTabela));
}

/* Quem deve vem primeiro: as que disseram que pagaram (estão à espera de
   ti), depois quem deve mais, e o nome a desempatar. Quem não deve nada
   fica no fim. */
function ordemDasDividas(equipas) {
    const avisou = (divida) => Boolean(divida)
        && divida.blocos.some((b) => b.estado === "PENDENTE" && b.pagamentoAvisadoEm);
    return [...equipas].sort((a, b) => {
        const da = estado.dividas.get(a.id);
        const db = estado.dividas.get(b.id);
        return (avisou(db) - avisou(da))
            || (Number(db ? db.totalPendente : 0) - Number(da ? da.totalPendente : 0))
            || a.nome.localeCompare(b.nome, "pt");
    });
}

function desenharListaEquipasDivida() {
    const lista = $("#lista-equipas-divida");
    const equipas = estado.detalhe.equipas;

    if (!equipas.length) {
        lista.innerHTML = `<p class="ajuda">Ainda não há equipas nesta liga.</p>`;
        return;
    }

    lista.innerHTML = ordemDasDividas(equipas).map((equipa) => {
        const divida = estado.dividas.get(equipa.id);
        return `
        <button class="cartao-jornada ${equipa.id === estado.equipaDividaId ? "selecionado" : ""}" data-equipa-divida="${equipa.id}">
            <strong>${texto(equipa.nome)}</strong>
            <small>${divida ? formatoMoeda(divida.totalPendente) : ""}</small>
            ${divida ? badgeEstado(divida.estado) : ""}
            ${divida && divida.blocos.some((b) => b.estado === "PENDENTE" && b.pagamentoAvisadoEm)
                ? `<span class="badge azul">Diz que pagou</span>` : ""}
        </button>`;
    }).join("");
}

function desenharDetalheDivida() {
    const painel = $("#detalhe-divida");
    const equipa = estado.detalhe.equipas.find((e) => e.id === estado.equipaDividaId);
    const divida = estado.dividas.get(estado.equipaDividaId);

    if (!equipa || !divida) {
        painel.innerHTML = `<p class="ajuda">Escolhe uma equipa para gerir a dívida.</p>`;
        return;
    }

    const temPendente = divida.blocos.some((bloco) => bloco.estado === "PENDENTE");
    // Apagar é a única acção desta aba que não se desfaz (marcar pago pode
    // ser um engano, mas o bloco continua lá); trancada numa liga terminada
    // como as outras acções que mexem em dinheiro.
    const leituraApenas = ligaSoDeLeitura();

    const linhasBlocos = divida.blocos.map((bloco) => `
        <tr>
            <td><input type="checkbox" data-selecionar-bloco="${bloco.id}" ${leituraApenas ? "disabled" : ""}></td>
            <td class="numero">${bloco.numeroBloco}</td>
            <td>${badgeTipoBloco(bloco.tipo, bloco.nome)}</td>
            <td class="numero">${formatoMoeda(bloco.valor)}</td>
            <td>${badgeEstado(bloco.estado)}${bloco.estado === "PENDENTE" && bloco.pagamentoAvisadoEm
                ? `<div class="diz-que-pagou">
                       <span class="badge azul" title="O treinador avisou que pagou. Confirma quando o dinheiro chegar.">Diz que pagou &middot; ${dataCurta(bloco.pagamentoAvisadoEm)}</span>
                       <button class="botao-texto" data-nao-recebi="${bloco.id}">Não recebi</button>
                   </div>`
                : ""}</td>
            <td class="numero">${bloco.estado === "PENDENTE"
                ? `<button class="botao pequeno" data-pagar-bloco="${bloco.id}">Marcar pago</button>`
                : ""}</td>
            <td class="numero">
                <button class="botao pequeno perigo" data-remover-bloco="${bloco.id}" ${leituraApenas ? "disabled" : ""}>
                    Apagar
                </button>
            </td>
        </tr>`).join("");

    painel.innerHTML = `
        <h3>${texto(equipa.nome)} ${badgeEstado(divida.estado)}</h3>
        <p class="ajuda">Total pendente: <strong>${formatoMoeda(divida.totalPendente)}</strong>${Number(divida.totalPendente) < 0
            ? " &middot; crédito da equipa: é a liga que lhe deve isto, de um acerto a favor dela." : ""}</p>

        <form class="formulario em-linha" data-form-bloco="${equipa.id}">
            <div>
                <label for="bloco-valor">Novo bloco (valor)</label>
                <input id="bloco-valor" type="number" min="0" step="0.01" placeholder="0.00" required>
            </div>
            <button type="submit" class="botao">Fechar bloco</button>
        </form>

        ${divida.blocos.length ? `
            <div class="tabela-rolavel">
                <table>
                    <thead>
                        <tr><th></th><th class="numero">Nº</th><th>Tipo</th><th class="numero">Valor</th>
                            <th>Estado</th><th></th><th></th></tr>
                    </thead>
                    <tbody>${linhasBlocos}</tbody>
                </table>
            </div>
            <div class="barra-acoes depois">
                <button class="botao perigo" data-apagar-selecionados="1" disabled>
                    Apagar selecionados (0)
                </button>
                <button class="botao primario" data-pagar-tudo="${equipa.id}" ${temPendente ? "" : "disabled"}>
                    Marcar tudo pago
                </button>
            </div>` : `<p class="ajuda">Ainda não há blocos registados.</p>`}`;
}

/* O botão "Apagar selecionados" não é redesenhado a cada checkbox (isso
   desmarcava todas as outras: o estado de "marcado" vive só no DOM, não em
   `estado`, de propósito — assim não há nada para voltar a sincronizar
   quando se muda de equipa ou de liga). Só o rótulo/estado do botão mudam. */
function atualizarBotaoApagarSelecionados() {
    const botao = document.querySelector("[data-apagar-selecionados]");
    if (!botao) {
        return;
    }
    const n = document.querySelectorAll("[data-selecionar-bloco]:checked").length;
    botao.textContent = `Apagar selecionados (${n})`;
    botao.disabled = n === 0 || ligaSoDeLeitura();
}

/* --------------------------------------------------------------- ações ---- */

/* Apaga um ou vários blocos de uma vez — usada tanto pelo "Apagar" de uma
   linha como pelo "Apagar selecionados", que só diferem na lista de ids e na
   mensagem. Um pedido só ao servidor: tudo ou nada lá dentro, sem ficar com
   metade apagado se um dos ids for inválido. */
function apagarBlocos(botao, ids, mensagemSucesso) {
    if (!ids.length) {
        return;
    }
    if (!confirm(`Apagar ${plural(ids.length, "bloco", "blocos")}? Não é possível desfazer.`)) {
        return;
    }
    executarNoBotao(botao, async () => {
        const equipaId = estado.equipaDividaId;
        await api(`/api/ligas/${estado.ligaId}/equipas/${equipaId}/divida/blocos`, {
            method: "DELETE",
            body: JSON.stringify({ blocoIds: ids })
        });
        await recarregar();
        mostrarAlerta(mensagemSucesso, "sucesso");
    });
}

/* Lançar uma jornada é escrever vinte números seguidos, e é a coisa que mais
   se faz nesta aplicação. Cada pontuação grava-se sozinha: pouco depois de se
   parar de escrever, ou logo que o campo perde o foco. O Enter grava já e
   salta para a equipa seguinte.

   O valor por gravar fica guardado aqui e não só no campo: se a tabela se
   redesenhar entretanto (a liga acabada de carregar, outra ação), o campo
   novo volta a mostrá-lo e a gravação usa-o, em vez de o perder.

   A gravação automática não redesenha a tabela. Redesenhar reordena as
   equipas pelas pontuações e mexia nas linhas debaixo dos dedos de quem está
   a escrever. O estado local é posto em dia com o que o servidor devolve, e o
   redesenho fica para o Enter ou para a próxima ação.

   Cada equipa tem a sua fila: uma gravação só parte quando a anterior da
   mesma equipa acabou, para um 12 mais lento nunca chegar depois do 15. */
const ESPERA_AUTOSAVE_MS = 700;
const gravacoes = new Map();

function gravacaoDe(equipaId) {
    if (!gravacoes.has(equipaId)) {
        gravacoes.set(equipaId, { temporizador: null, fila: Promise.resolve(), pendente: false, valor: "" });
    }
    return gravacoes.get(equipaId);
}

function marcarGravacao(equipaId, texto, classe = "") {
    const marca = document.querySelector(`[data-estado-gravacao="${equipaId}"]`);
    if (marca) {
        marca.textContent = texto;
        marca.className = `estado-gravacao ${classe}`.trim();
    }
}

function valorGravadoDe(equipaId) {
    const jornada = estado.detalhe && estado.detalhe.jornadas.find((j) => j.id === estado.jornadaId);
    const resultado = jornada && jornada.resultados.find((r) => r.equipaId === equipaId);
    return resultado ? String(resultado.pontuacao) : "";
}

/* O valor escrito e ainda não gravado desta equipa, ou null. Só conta na
   jornada em que foi escrito. */
function valorPorGravarDe(equipaId) {
    const gravacao = gravacoes.get(equipaId);
    return gravacao && gravacao.pendente && gravacao.jornadaId === estado.jornadaId ? gravacao.valor : null;
}

function agendarGravacao(equipaId, valor) {
    const gravacao = gravacaoDe(equipaId);
    gravacao.valor = valor;
    gravacao.jornadaId = estado.jornadaId;
    clearTimeout(gravacao.temporizador);
    gravacao.pendente = true;
    marcarGravacao(equipaId, "Por guardar", "pendente");
    gravacao.temporizador = setTimeout(() => gravarPontuacao(equipaId), ESPERA_AUTOSAVE_MS);
}

/* Grava o que está no campo, se for diferente do que está gravado. Devolve
   true se no fim o campo e o servidor estiverem de acordo. */
function gravarPontuacao(equipaId) {
    const gravacao = gravacaoDe(equipaId);
    clearTimeout(gravacao.temporizador);
    const ligaId = estado.ligaId;
    const jornadaId = gravacao.jornadaId || estado.jornadaId;

    gravacao.fila = gravacao.fila.then(async () => {
        if (!gravacao.pendente) {
            return true;
        }
        const valor = gravacao.valor;
        if (valor === "" || (jornadaId === estado.jornadaId && valor === valorGravadoDe(equipaId))) {
            gravacao.pendente = false;
            marcarGravacao(equipaId, valor === "" ? "" : "Guardado", valor === "" ? "" : "ok");
            return true;
        }
        if (!/^\d+$/.test(valor)) {
            marcarGravacao(equipaId, "Número inválido", "erro");
            return false;
        }
        marcarGravacao(equipaId, "A guardar…", "pendente");
        try {
            const resultado = await api(`/api/ligas/${ligaId}/jornadas/${jornadaId}/resultados`, {
                method: "PUT",
                body: JSON.stringify({ equipaId, pontuacao: Number(valor) })
            });
            const jornada = estado.detalhe && estado.detalhe.jornadas.find((j) => j.id === jornadaId);
            if (jornada) {
                jornada.resultados = jornada.resultados.filter((r) => r.equipaId !== equipaId).concat(resultado);
            }
            // Pode ter mudado outra vez enquanto o pedido corria: nesse caso
            // há outra gravação agendada, que trata da marca.
            if (gravacao.valor === valor) {
                gravacao.pendente = false;
                marcarGravacao(equipaId, "Guardado", "ok");
            }
            const fechar = document.querySelector(`[data-fechar="${jornadaId}"]`);
            if (fechar && !ligaSoDeLeitura()) {
                fechar.disabled = false;
            }
            return true;
        } catch (erro) {
            marcarGravacao(equipaId, "Não guardou", "erro");
            mostrarAlerta(erro.message);
            return false;
        }
    });
    return gravacao.fila;
}

/* Antes de qualquer ação que recarregue ou feche a jornada: o que ainda está
   à espera do temporizador grava-se já, e espera-se pelo que está a caminho. */
async function gravarPendentes() {
    const pendentes = [...gravacoes.entries()].filter(([, g]) => g.pendente).map(([id]) => gravarPontuacao(id));
    const correu = await Promise.all(pendentes);
    return correu.every(Boolean);
}

async function guardarESaltar(equipaId) {
    const campos = [...document.querySelectorAll("[data-pontuacao]")];
    const campo = document.querySelector(`[data-pontuacao="${equipaId}"]`);
    const seguinte = campos[campos.indexOf(campo) + 1];
    if (!campo || campo.value.trim() === "") {
        mostrarAlerta("Indica uma pontuação.");
        return;
    }
    const gravacao = gravacaoDe(equipaId);
    gravacao.valor = campo.value.trim();
    gravacao.jornadaId = estado.jornadaId;
    gravacao.pendente = true;
    if (!(await gravarPendentes())) {
        return;
    }
    // O Enter é o momento de arrumar a tabela pelas pontuações.
    desenharJornadaSelecionada();
    if (seguinte) {
        const redesenhado = document.querySelector(`[data-pontuacao="${seguinte.dataset.pontuacao}"]`);
        if (redesenhado) {
            redesenhado.focus();
            redesenhado.select();
        }
    }
}

document.addEventListener("input", (evento) => {
    const campo = evento.target.closest("[data-pontuacao]");
    if (campo) {
        agendarGravacao(campo.dataset.pontuacao, campo.value.trim());
    }
});

// Sair do campo grava logo, sem redesenhar: um redesenho aqui substituía o
// botão em que se está a carregar antes de o clique chegar a ele.
document.addEventListener("change", (evento) => {
    const campo = evento.target.closest("[data-pontuacao]");
    if (campo) {
        gravarPontuacao(campo.dataset.pontuacao);
    }
});

window.addEventListener("beforeunload", (evento) => {
    if ([...gravacoes.values()].some((g) => g.pendente)) {
        evento.preventDefault();
        evento.returnValue = "";
    }
});

// O Enter num campo de pontuação grava já e salta para a equipa seguinte. São
// campos soltos numa tabela, não um formulário, por isso o browser não faz
// isto sozinho.
/* A tabela da correção não se redesenha a cada tecla nem quando o campo perde
   o foco. A cada tecla só se guarda o valor; o redesenho (posições, "era X",
   empates) espera pelo Enter ou por se entrar noutro campo da correção.

   Redesenhar ao perder o foco parecia o natural, mas o foco perde-se no
   mousedown de um clique: o botão "Guardar correção" era substituído antes do
   mouseup e o clique não chegava a acontecer. Por isso o botão também não
   confia no que está desenhado e recalcula tudo quando é carregado. */
function redesenharCorrecaoEFocar(equipaId) {
    estado.correcao.porDesenhar = false;
    desenharJornadaSelecionada();
    const campo = document.querySelector(`[data-correcao-pontos="${equipaId}"]`);
    if (campo) {
        campo.focus();
        campo.select();
    }
}

document.addEventListener("input", (evento) => {
    const campo = evento.target.closest("[data-correcao-pontos]");
    if (!campo || !estado.correcao || !estado.correcao.pontos) {
        return;
    }
    estado.correcao.pontos.set(campo.dataset.correcaoPontos, campo.value.trim());
    estado.correcao.porDesenhar = true;
});

document.addEventListener("focusin", (evento) => {
    const campo = evento.target.closest("[data-correcao-pontos]");
    if (!campo || !estado.correcao || !estado.correcao.porDesenhar) {
        return;
    }
    redesenharCorrecaoEFocar(campo.dataset.correcaoPontos);
});

document.addEventListener("keydown", (evento) => {
    if (evento.key !== "Enter") {
        return;
    }
    const campoCorrecao = evento.target.closest("[data-correcao-pontos]");
    if (campoCorrecao) {
        evento.preventDefault();
        if (estado.correcao) {
            redesenharCorrecaoEFocar(campoCorrecao.dataset.correcaoPontos);
        }
        return;
    }
    const campo = evento.target.closest("[data-pontuacao]");
    if (!campo) {
        return;
    }
    evento.preventDefault();
    guardarESaltar(campo.dataset.pontuacao);
});

function selecionarTab(tab) {
    estado.tab = tab;
    document.querySelectorAll(".separador")
        .forEach((botao) => botao.classList.toggle("ativo", botao.dataset.tab === tab));
    document.querySelectorAll(".tab")
        .forEach((seccao) => seccao.classList.toggle("oculto", seccao.id !== `tab-${tab}`));
    if (tab === "dividas" && estado.ligaId) {
        executar(carregarDividas);
    }
}

$("#regra-escala").addEventListener("change", mostrarCamposDaEscala);

/* Acrescentar uma cobrança guarda logo a regra: uma cobrança que ficasse só no
   ecrã, à espera de outro botão, perdia-se ao recarregar e ninguém dava por
   isso senão no dia em que ela não acontecesse. */
$("#form-cobranca").addEventListener("submit", (evento) => {
    evento.preventDefault();
    const nome = $("#cobranca-nome").value.trim();
    const jornada = Number($("#cobranca-jornada").value || 0);
    const tabela = $("#cobranca-tabela").value.trim();

    if (!nome || jornada < 1 || !tabela) {
        mostrarAlerta("A cobrança precisa de nome, jornada oficial e tabela.");
        return;
    }

    executar(async () => {
        await guardarCobrancas([
            ...(estado.cobrancas || []).map((c) => ({ nome: c.nome, jornadaOficial: c.jornadaOficial, tabela: c.tabela })),
            { nome, jornadaOficial: jornada, tabela }
        ]);
        $("#cobranca-nome").value = "";
        $("#cobranca-jornada").value = "";
        $("#cobranca-tabela").value = "";
        mostrarAlerta(`Cobrança "${nome}" guardada.`, "sucesso");
    });
});

/* A regra e as cobranças guardam-se no mesmo pedido: são a mesma regra. */
async function guardarCobrancas(cobrancas) {
    const r = estado.regraDivida;
    await api(`/api/ligas/${estado.ligaId}/regra-divida`, {
        method: "PUT",
        body: JSON.stringify({
            valorInscricao: r ? r.valorInscricao : 0,
            valorInicial: r ? r.valorInicial : 0,
            incremento: r ? r.incremento : 0,
            equipasPorEscalao: r ? r.equipasPorEscalao : 1,
            valorMaximo: r ? r.valorMaximo : 0,
            jornadasPorBloco: r ? r.jornadasPorBloco : 1,
            escala: r ? r.escala : "FORMULA",
            tabela: r ? r.tabela : null,
            cobraTreino: r ? r.cobraTreino : true,
            cobrancas
        })
    });
    await recarregar();
}

$("#form-regra-divida").addEventListener("submit", (evento) => {
    evento.preventDefault();
    executar(async () => {
        // Duas coisas diferentes num formulário só: a regra é da cobrança, os
        // pontos do treino são do formato da liga. Primeiro a liga, porque a
        // regra é a que o gestor veio aqui guardar e é a que tem de mandar a
        // mensagem no fim.
        await api(`/api/ligas/${estado.ligaId}`, {
            method: "PATCH",
            body: JSON.stringify({ pontosTreinoContam: $("#liga-pontos-treino").checked })
        });

        await api(`/api/ligas/${estado.ligaId}/regra-divida`, {
            method: "PUT",
            body: JSON.stringify({
                valorInscricao: Number($("#regra-inscricao").value || 0),
                valorInicial: Number($("#regra-inicial").value || 0),
                incremento: Number($("#regra-incremento").value || 0),
                equipasPorEscalao: Number($("#regra-escalao").value || 1),
                valorMaximo: Number($("#regra-maximo").value || 0),
                valorUltimoManual: $("#regra-ultimo-manual").value ? Number($("#regra-ultimo-manual").value) : null,
                jornadasPorBloco: Number($("#regra-jornadas").value || 1),
                escala: $("#regra-escala").value,
                tabela: $("#regra-tabela").value,
                cobraTreino: $("#regra-cobra-treino").checked,
                cobrancas: (estado.cobrancas || []).map((cobranca) => ({
                    nome: cobranca.nome,
                    jornadaOficial: cobranca.jornadaOficial,
                    tabela: cobranca.tabela
                }))
            })
        });
        await recarregar();
        mostrarAlerta("Regra de dívida guardada.", "sucesso");
    });
});

// O formulário de "novo bloco" nasce dentro do detalhe da dívida, criado de
// novo a cada equipa escolhida — por isso o envio é delegado, como os
// cliques mais abaixo, em vez de um listener preso a um elemento fixo.
document.addEventListener("submit", (evento) => {
    const form = evento.target.closest("[data-form-bloco]");
    if (!form) {
        return;
    }
    evento.preventDefault();
    executar(async () => {
        const equipaId = form.dataset.formBloco;
        const valor = form.querySelector("#bloco-valor").value;
        await api(`/api/ligas/${estado.ligaId}/equipas/${equipaId}/divida/blocos`, {
            method: "POST",
            body: JSON.stringify({ valor: Number(valor) })
        });
        await recarregar();
        mostrarAlerta("Bloco registado.", "sucesso");
    });
});

$("#form-liga").addEventListener("submit", (evento) => {
    evento.preventDefault();
    executar(async () => {
        const liga = await api("/api/ligas", {
            method: "POST",
            body: JSON.stringify({
                nome: $("#liga-nome").value.trim(),
                maxEquipas: Number($("#liga-max").value)
            })
        });
        $("#liga-nome").value = "";
        estado.ligaId = liga.id;
        estado.jornadaId = null;
        await recarregar();
        mostrarAlerta(`Liga "${liga.nome}" criada.`, "sucesso");
    });
});

$("#form-pagamento").addEventListener("submit", (evento) => {
    evento.preventDefault();
    const botao = evento.currentTarget.querySelector("button[type=submit]");
    executarNoBotao(botao, async () => {
        await api(`/api/ligas/${estado.ligaId}/pagamento`, {
            method: "PUT",
            body: JSON.stringify({
                iban: $("#pagamento-iban").value,
                mbway: $("#pagamento-mbway").value,
                nota: $("#pagamento-nota").value
            })
        });
        // Volta a preencher com o que o servidor guardou (IBAN em grupos de
        // quatro, MB Way sem indicativo), para o gestor ver o que ficou.
        estado.pagamentoDaLiga = null;
        await recarregar();
        mostrarAlerta("Dados de pagamento guardados.", "sucesso");
    });
});

$("#liga-avisos-email").addEventListener("change", (evento) => {
    const caixa = evento.currentTarget;
    const ligar = caixa.checked;
    caixa.disabled = true;
    executar(async () => {
        try {
            await api(`/api/ligas/${estado.ligaId}`, {
                method: "PATCH",
                body: JSON.stringify({ avisosEmail: ligar })
            });
        } catch (erro) {
            // O visto tem de voltar a dizer a verdade, que é o que ficou gravado.
            caixa.checked = !ligar;
            throw erro;
        } finally {
            caixa.disabled = false;
        }
        await recarregar();
        mostrarAlerta(ligar
            ? "Avisos ligados: o próximo bloco desta liga já segue por email."
            : "Avisos desligados.", "sucesso");
    });
});

/* Exportar a classificação geral, ou a jornada aberta no painel, como PNG
   (ver exportar-png.js). */
document.addEventListener("click", (evento) => {
    const botao = evento.target.closest("[data-exportar-png]");
    if (!botao || !estado.detalhe) {
        return;
    }
    const detalhe = estado.detalhe;
    const logo = detalhe.liga.temLogo ? `/api/ligas/${detalhe.liga.id}/logo?v=${estado.logoV}` : null;
    botao.disabled = true;
    const tipo = botao.dataset.exportarPng;
    const trabalho = tipo === "convite"
        ? exportarConvitePng(detalhe.liga.nome, detalhe.classificacao, detalhe.liga.zonaJantar, logo,
            estado.jantar ? estado.jantar.jornadasQueFaltam : null)
        : tipo === "geral"
        ? exportarGeralPng(detalhe.liga.nome, detalhe.classificacao, detalhe.jornadas, logo, detalhe.liga.zonaJantar)
        : exportarJornadaPng(detalhe.liga.nome, detalhe.jornadas.find((j) => j.id === estado.jornadaId), logo);
    trabalho
        .catch(() => mostrarAlerta("Não foi possível criar a imagem."))
        .finally(() => { botao.disabled = false; });
});

$("#btn-lembrar-dividas").addEventListener("click", async (evento) => {
    const botao = evento.currentTarget;
    if (botao.disabled || !confirm("Enviar um email a cada treinador desta liga que tenha alguma coisa por pagar?")) {
        return;
    }
    botao.disabled = true;
    try {
        const ligaId = estado.ligaId;
        const resultado = await api(`/api/ligas/${ligaId}/lembrete-dividas`, { method: "POST" });
        estado.lembreteDaLiga = ligaId;
        await recarregar();
        $("#resultado-lembrete").innerHTML = resultado.semAviso.length
            ? `<p class="ajuda">Sem aviso por email (sem conta, ou com os avisos desligados), lembra à mão:
                ${resultado.semAviso.map(texto).join(", ")}.</p>`
            : "";
        mostrarAlerta(resultado.aCaminho === 0
            ? (resultado.semAviso.length
                ? "Nenhum email enviado: quem deve não recebe avisos por email."
                : "Ninguém tem nada por pagar nesta liga.")
            : `${plural(resultado.aCaminho, "lembrete", "lembretes")} a caminho.`,
            resultado.aCaminho === 0 ? "aviso" : "sucesso");
    } catch (erro) {
        mostrarAlerta(erro.message);
    } finally {
        botao.disabled = false;
    }
});

$("#btn-convidar-todos").addEventListener("click", (evento) => {
    if (!confirm("Convidar os treinadores de todas as equipas activas que ainda não têm conta?")) {
        return;
    }
    executarNoBotao(evento.currentTarget, async () => {
        const resultado = await api(`/api/ligas/${estado.ligaId}/convites-treinador`, { method: "POST" });
        estado.convitesEmMassa = resultado;
        await recarregar();
        desenharResultadoEmMassa(resultado);
        mostrarAlerta(resultado.convidadas === 0
            ? "Não há treinadores por convidar nesta liga."
            : `${plural(resultado.convidadas, "convite", "convites")}, ${resultado.enviadas} por email.`,
            "sucesso");
    });
});

$("#form-equipa").addEventListener("submit", (evento) => {
    evento.preventDefault();
    executar(async () => {
        await api(`/api/ligas/${estado.ligaId}/equipas`, {
            method: "POST",
            body: JSON.stringify({
                nome: $("#equipa-nome").value.trim(),
                treinador: $("#equipa-treinador").value.trim(),
                // Com email, o convite segue sozinho quando o convidares.
                treinadorEmail: $("#equipa-treinador-email").value.trim()
            })
        });
        $("#equipa-nome").value = "";
        $("#equipa-treinador").value = "";
        $("#equipa-treinador-email").value = "";
        // A equipa pode ter sido logo cobrada a inscrição, se a liga tiver regra.
        await recarregar();
        mostrarAlerta("Equipa adicionada.", "sucesso");
    });
});

$("#btn-terminar").addEventListener("click", () => {
    if (!confirm("Terminar esta liga? Depois disso não é possível adicionar equipas nem abrir jornadas.")) {
        return;
    }
    executar(async () => {
        await api(`/api/ligas/${estado.ligaId}/terminar`, { method: "POST" });
        await recarregar();
        mostrarAlerta("Liga terminada.", "sucesso");
    });
});

$("#liga-logo").addEventListener("click", () => $("#input-logo").click());

$("#input-logo").addEventListener("change", (evento) => {
    const ficheiro = evento.target.files[0];
    evento.target.value = "";  // permite reescolher o mesmo ficheiro a seguir
    if (!ficheiro) {
        return;
    }
    executar(async () => {
        const dados = new FormData();
        dados.append("ficheiro", ficheiro);
        await api(`/api/ligas/${estado.ligaId}/logo`, { method: "POST", body: dados });
        estado.logoV = Date.now();
        await recarregar();
        mostrarAlerta("Logo da liga atualizado.", "sucesso");
    });
});

$("#btn-logo-remover").addEventListener("click", () => {
    if (!confirm("Remover o logo desta liga?")) {
        return;
    }
    executar(async () => {
        await api(`/api/ligas/${estado.ligaId}/logo`, { method: "DELETE" });
        estado.logoV = Date.now();
        await recarregar();
        mostrarAlerta("Logo removido.", "sucesso");
    });
});

$("#btn-abrir-jornada").addEventListener("click", () => {
    executar(async () => {
        const jornada = await api(`/api/ligas/${estado.ligaId}/jornadas`, { method: "POST" });
        estado.jornadaId = jornada.id;
        await recarregar();
        mostrarAlerta(`Jornada ${jornada.numero} (${jornada.tipo.toLowerCase()}) aberta.`, "sucesso");
    });
});

document.querySelectorAll(".separador")
    .forEach((botao) => botao.addEventListener("click", () => selecionarTab(botao.dataset.tab)));

document.addEventListener("click", async (evento) => {
    const alvo = evento.target.closest(
        "[data-liga], [data-jornada], [data-desistencia], [data-fechar], [data-reabrir], " +
        "[data-equipa-divida], [data-pagar-bloco], [data-pagar-tudo], [data-convidar-treinador], [data-nao-recebi], " +
        "[data-selecionar-bloco], [data-remover-bloco], [data-apagar-selecionados], " +
        "[data-revogar-convite], [data-editar-equipa], [data-editar-treinador], [data-desligar-conta], " +
        "[data-copiar-convites], [data-fechar-convites], " +
        "[data-remover-cobranca], [data-cobranca-mover], [data-cobranca-confirmar], " +
        "[data-desempate-mover], [data-confirmar-desempate], " +
        "[data-desempate-geral-mover], [data-confirmar-desempate-geral], " +
        "[data-corrigir], [data-cancelar-correcao], [data-correcao-mover], [data-guardar-correcao]"
    );
    if (!alvo) {
        return;
    }

    // Uma pontuação ainda à espera do auto save grava-se antes de a ação
    // recarregar a liga ou fechar a jornada. Fechar sem ela fechava com um
    // resultado a menos.
    const gravouTudo = await gravarPendentes();
    if (alvo.dataset.fechar && !gravouTudo) {
        mostrarAlerta("Há uma pontuação que não foi guardada. Corrige-a antes de fechar a jornada.");
        return;
    }

    if (alvo.dataset.liga) {
        estado.ligaId = alvo.dataset.liga;
        lembrarLiga(estado.ligaId);
        estado.jornadaId = null;
        estado.equipaDividaId = null;
        estado.correcao = null;
        // Os links são da liga anterior: não podem ficar aqui a dar a ideia
        // de que são desta.
        estado.convitesEmMassa = null;
        desenharResultadoEmMassa(null);
        executar(() => Carregamento.aAtualizar($("#detalhe-liga"), recarregar));
        return;
    }

    if (alvo.dataset.jornada) {
        estado.jornadaId = alvo.dataset.jornada;
        // Uma correção a meio é da jornada que estava aberta, não desta.
        if (estado.correcao && estado.correcao.jornadaId !== estado.jornadaId) {
            estado.correcao = null;
        }
        desenharJornadas(estado.detalhe.jornadas);
        desenharJornadaSelecionada();
        return;
    }

    if (alvo.dataset.naoRecebi) {
        if (!confirm("Tirar a marca de \"diz que pagou\" deste bloco? Continua por pagar.")) {
            return;
        }
        executarNoBotao(alvo, async () => {
            await api(`/api/ligas/${estado.ligaId}/equipas/${estado.equipaDividaId}/divida/blocos/${alvo.dataset.naoRecebi}/nao-recebi`,
                { method: "POST" });
            await recarregar();
            mostrarAlerta("Marca retirada: o bloco continua por pagar.", "sucesso");
        });
        return;
    }

    if (alvo.dataset.desistencia) {
        if (!confirm("Registar a desistência desta equipa?")) {
            return;
        }
        executar(async () => {
            await api(`/api/ligas/${estado.ligaId}/equipas/${alvo.dataset.desistencia}/desistencia`, { method: "POST" });
            await recarregar();
            mostrarAlerta("Desistência registada.", "sucesso");
        });
        return;
    }

    if (alvo.dataset.fechar) {
        if (!confirm("Fechar esta jornada?")) {
            return;
        }
        // Com o botão travado: fechar duas vezes ao mesmo tempo chegava a
        // cobrar o bloco a dobrar (o servidor já o recusa desde que a jornada
        // tem versão, mas o segundo clique passava a dar um erro na cara de
        // quem só carregou depressa).
        executarNoBotao(alvo, async () => {
            const jornada = await api(
                `/api/ligas/${estado.ligaId}/jornadas/${alvo.dataset.fechar}/fechar`, { method: "POST" });
            estado.desempate = null;
            // Pode ter fechado um bloco de dívida sozinha, se a liga tiver regra.
            await recarregar();
            // Não é um erro: a jornada não fechou porque falta uma decisão tua.
            mostrarAlerta(...(jornada.estado === "DESEMPATE"
                ? ["Há equipas empatadas: desfaz o empate para a jornada fechar.", "aviso"]
                : ["Jornada fechada.", "sucesso"]));
        });
        return;
    }

    if (alvo.dataset.corrigir) {
        estado.correcao = { jornadaId: alvo.dataset.corrigir, pontos: null };
        desenharJornadaSelecionada();
        const primeiro = document.querySelector("[data-correcao-pontos]");
        if (primeiro) {
            primeiro.focus();
        }
        return;
    }

    if (alvo.dataset.cancelarCorrecao) {
        estado.correcao = null;
        desenharJornadaSelecionada();
        return;
    }

    if (alvo.dataset.correcaoMover) {
        if (!estado.correcao || !estado.correcao.grupos) {
            return;
        }
        const grupo = estado.correcao.grupos[Number(alvo.dataset.correcaoGrupo)];
        const indice = Number(alvo.dataset.correcaoIndice);
        const destino = alvo.dataset.correcaoMover === "cima" ? indice - 1 : indice + 1;
        if (!grupo || destino < 0 || destino >= grupo.equipas.length) {
            return;
        }
        // grupo.equipas é o mesmo array guardado em estado.correcao.ordens:
        // trocar aqui é o que faz a ordem sobreviver ao redesenho.
        [grupo.equipas[indice], grupo.equipas[destino]] = [grupo.equipas[destino], grupo.equipas[indice]];
        desenharJornadaSelecionada();
        return;
    }

    if (alvo.dataset.guardarCorrecao) {
        const correcao = estado.correcao;
        const jornada = estado.detalhe.jornadas.find((j) => j.id === alvo.dataset.guardarCorrecao);
        if (!correcao || !correcao.pontos || !jornada) {
            return;
        }
        // O que está desenhado pode estar atrasado em relação ao que foi
        // escrito (ver redesenharCorrecaoEFocar): recalcula-se aqui.
        const empatesVistos = correcao.grupos.map((grupo) => grupo.chave).join("|");
        prepararCorrecao(jornada);
        if (!correcao.valida) {
            desenharJornadaSelecionada();
            mostrarAlerta("Há uma pontuação vazia ou inválida: só números inteiros, de zero para cima.");
            return;
        }
        if (!correcao.mudadas.length) {
            desenharJornadaSelecionada();
            mostrarAlerta("Ainda não mudaste nenhuma pontuação.", "aviso");
            return;
        }
        if (correcao.grupos.map((grupo) => grupo.chave).join("|") !== empatesVistos) {
            desenharJornadaSelecionada();
            mostrarAlerta("Com estas pontuações ficam equipas empatadas: confirma a ordem delas e volta a guardar.", "aviso");
            return;
        }
        const pontuacoes = correcao.mudadas.map((resultado) => ({
            equipaId: resultado.equipaId,
            pontuacao: Number(correcao.pontos.get(resultado.equipaId))
        }));
        const ordem = correcao.grupos.flatMap((grupo) => grupo.equipas.map((equipa) => equipa.id));
        const nomes = correcao.mudadas.map((r) => r.equipa).join(", ");
        if (!confirm(`Guardar a correção (${nomes})? Se a jornada já tiver sido cobrada, a diferença entra na dívida de cada equipa como acerto.`)) {
            return;
        }
        executarNoBotao(alvo, async () => {
            const resposta = await api(
                `/api/ligas/${estado.ligaId}/jornadas/${alvo.dataset.guardarCorrecao}/corrigir`, {
                    method: "POST",
                    body: JSON.stringify({ pontuacoes, ordem })
                });
            estado.correcao = null;
            await recarregar();
            if (resposta.avisos.length) {
                mostrarAlerta("Correção guardada, mas há uma cobrança de época que não foi recalculada: vê as correções da jornada.", "aviso");
            } else if (resposta.acertos.length) {
                mostrarAlerta(`Correção guardada, com ${plural(resposta.acertos.length, "acerto", "acertos")} de dinheiro: vê as correções da jornada.`, "sucesso");
            } else {
                mostrarAlerta("Correção guardada.", "sucesso");
            }
        });
        return;
    }

    if (alvo.dataset.reabrir) {
        if (!confirm("Reabrir esta jornada? As posições atribuídas ao fechá-la são recalculadas quando voltar a fechar.")) {
            return;
        }
        executarNoBotao(alvo, async () => {
            await api(`/api/ligas/${estado.ligaId}/jornadas/${alvo.dataset.reabrir}/reabrir`, { method: "POST" });
            await recarregar();
            mostrarAlerta("Jornada reaberta.", "sucesso");
        });
        return;
    }

    if (alvo.dataset.desempateMover) {
        // O painel ainda está no ecrã enquanto um pedido anterior corre, e
        // esse pedido limpa o estado a meio — sem isto, carregar numa seta
        // nessa janela rebentava com um erro na consola e não fazia nada.
        if (!estado.desempate) {
            return;
        }
        const grupo = estado.desempate.grupos[Number(alvo.dataset.desempateGrupo)];
        const indice = Number(alvo.dataset.desempateIndice);
        const destino = alvo.dataset.desempateMover === "cima" ? indice - 1 : indice + 1;
        if (destino < 0 || destino >= grupo.equipas.length) {
            return;
        }
        [grupo.equipas[indice], grupo.equipas[destino]] = [grupo.equipas[destino], grupo.equipas[indice]];
        desenharJornadaSelecionada();
        return;
    }

    if (alvo.dataset.confirmarDesempate) {
        if (!estado.desempate) {
            return;
        }
        alvo.disabled = true;
        // Uma lista só, com todos os grupos por ordem: o servidor volta a
        // ordenar por pontuação, portanto isto nunca troca equipas entre
        // pontuações diferentes.
        const ordem = estado.desempate.grupos.flatMap((grupo) => grupo.equipas.map((equipa) => equipa.id));
        executar(async () => {
            await api(`/api/ligas/${estado.ligaId}/jornadas/${alvo.dataset.confirmarDesempate}/desempate`, {
                method: "POST",
                body: JSON.stringify({ ordem })
            });
            estado.desempate = null;
            await recarregar();
            mostrarAlerta("Desempate resolvido e jornada fechada.", "sucesso");
        });
        return;
    }

    if (alvo.dataset.desempateGeralMover) {
        // Mesma proteção que o desempate de jornada: um pedido anterior pode
        // ter limpo o painel a meio.
        if (!estado.desempateGeral) {
            return;
        }
        const grupo = estado.desempateGeral.grupos[Number(alvo.dataset.desempateGeralGrupo)];
        const indice = Number(alvo.dataset.desempateGeralIndice);
        const destino = alvo.dataset.desempateGeralMover === "cima" ? indice - 1 : indice + 1;
        if (destino < 0 || destino >= grupo.equipas.length) {
            return;
        }
        [grupo.equipas[indice], grupo.equipas[destino]] = [grupo.equipas[destino], grupo.equipas[indice]];
        desenharClassificacao(estado.detalhe.classificacao);
        return;
    }

    if (alvo.dataset.confirmarDesempateGeral) {
        if (!estado.desempateGeral) {
            return;
        }
        alvo.disabled = true;
        // Uma lista só, com todos os grupos por ordem: o servidor volta a
        // ordenar por pontos, portanto isto nunca troca equipas entre grupos
        // de pontos diferentes.
        const ordem = estado.desempateGeral.grupos.flatMap((grupo) => grupo.equipas.map((equipa) => equipa.id));
        executar(async () => {
            await api(`/api/ligas/${estado.ligaId}/classificacao/desempate`, {
                method: "PUT",
                body: JSON.stringify({ ordem })
            });
            estado.desempateGeral = null;
            await recarregar();
            mostrarAlerta("Desempate resolvido.", "sucesso");
        });
        return;
    }

    if (alvo.dataset.equipaDivida) {
        estado.equipaDividaId = alvo.dataset.equipaDivida;
        desenharListaEquipasDivida();
        desenharDetalheDivida();
        return;
    }

    if (alvo.dataset.selecionarBloco) {
        atualizarBotaoApagarSelecionados();
        return;
    }

    if (alvo.dataset.removerBloco) {
        apagarBlocos(alvo, [alvo.dataset.removerBloco], "Bloco apagado.");
        return;
    }

    if (alvo.dataset.apagarSelecionados) {
        const ids = [...document.querySelectorAll("[data-selecionar-bloco]:checked")]
            .map((caixa) => caixa.dataset.selecionarBloco);
        apagarBlocos(alvo, ids, "Blocos apagados.");
        return;
    }

    if (alvo.dataset.pagarBloco) {
        if (!confirm("Marcar este bloco como pago?")) {
            return;
        }
        executar(async () => {
            const equipaId = estado.equipaDividaId;
            await api(`/api/ligas/${estado.ligaId}/equipas/${equipaId}/divida/blocos/${alvo.dataset.pagarBloco}/pagar`,
                { method: "POST" });
            await recarregar();
            mostrarAlerta("Bloco marcado como pago.", "sucesso");
        });
        return;
    }

    if (alvo.dataset.pagarTudo) {
        if (!confirm("Marcar toda a dívida desta equipa como paga?")) {
            return;
        }
        executar(async () => {
            const equipaId = alvo.dataset.pagarTudo;
            await api(`/api/ligas/${estado.ligaId}/equipas/${equipaId}/divida/pagar`, { method: "POST" });
            await recarregar();
            mostrarAlerta("Dívida paga.", "sucesso");
        });
        return;
    }

    if (alvo.dataset.convidarTreinador) {
        executarNoBotao(alvo, async () => {
            const equipaId = alvo.dataset.convidarTreinador;
            // Sem diasValidade: o servidor usa a validade por omissão. Pedir um
            // convite eterno daqui era espalhar uma credencial sem prazo.
            const convite = await api(`/api/ligas/${estado.ligaId}/equipas/${equipaId}/convites-treinador`, {
                method: "POST",
                body: JSON.stringify({ diasValidade: null })
            });
            const copiado = await copiar(convite.link);
            await recarregar();
            mostrarAlerta(mensagemDoConvite(convite, copiado),
                convite.envio === "FALHOU" ? "aviso" : "sucesso");
        });
        return;
    }

    if (alvo.dataset.revogarConvite) {
        if (!confirm("Revogar este convite? O link deixa de funcionar.")) {
            return;
        }
        executar(async () => {
            const equipaId = alvo.dataset.equipaConvite;
            await api(`/api/ligas/${estado.ligaId}/equipas/${equipaId}/convites-treinador/${alvo.dataset.revogarConvite}`,
                { method: "DELETE" });
            await recarregar();
            mostrarAlerta("Convite revogado.", "sucesso");
        });
        return;
    }

    if (alvo.dataset.editarEquipa) {
        const nome = prompt("Nome da equipa:", alvo.dataset.nomeEquipa || "");
        if (nome === null || !nome.trim() || nome.trim() === alvo.dataset.nomeEquipa) {
            return;
        }
        executar(async () => {
            await api(`/api/ligas/${estado.ligaId}/equipas/${alvo.dataset.editarEquipa}`, {
                method: "PATCH",
                body: JSON.stringify({ nome: nome.trim() })
            });
            await recarregar();
            mostrarAlerta("Equipa renomeada.", "sucesso");
        });
        return;
    }

    if (alvo.dataset.editarTreinador) {
        const nome = prompt("Nome do treinador desta equipa:", alvo.dataset.nomeTreinador || "");
        if (nome === null || !nome.trim()) {
            return;
        }
        // Deixar em branco apaga o email: um treinador sem contacto é um estado
        // normal, não um campo por preencher.
        const email = prompt("Email do treinador (deixa vazio para não guardar nenhum):",
            alvo.dataset.emailTreinador || "");
        if (email === null) {
            return;
        }
        executar(async () => {
            await api(`/api/ligas/${estado.ligaId}/equipas/${alvo.dataset.editarTreinador}/treinador`, {
                method: "PATCH",
                body: JSON.stringify({ nome: nome.trim(), email: email.trim() })
            });
            await recarregar();
            mostrarAlerta("Treinador alterado.", "sucesso");
        });
        return;
    }

    if (alvo.dataset.copiarConvites) {
        executar(async () => {
            const copiado = await copiar(textoDosConvites(estado.convitesEmMassa));
            mostrarAlerta(copiado
                ? "Links copiados. Cola-os onde falas com os treinadores."
                : "Não foi possível copiar. Os links estão aí em cima.", copiado ? "sucesso" : "aviso");
        });
        return;
    }

    if (alvo.dataset.fecharConvites) {
        estado.convitesEmMassa = null;
        desenharResultadoEmMassa(null);
        return;
    }

    if (alvo.dataset.removerCobranca) {
        if (!confirm(`Remover a cobrança "${alvo.dataset.removerCobranca}"?`)) {
            return;
        }
        executar(async () => {
            await guardarCobrancas((estado.cobrancas || [])
                .filter((c) => c.nome !== alvo.dataset.removerCobranca)
                .map((c) => ({ nome: c.nome, jornadaOficial: c.jornadaOficial, tabela: c.tabela })));
            mostrarAlerta("Cobrança removida.", "sucesso");
        });
        return;
    }

    if (alvo.dataset.cobrancaMover) {
        const cobranca = (estado.cobrancas || []).find((c) => c.id === alvo.dataset.cobrancaMover);
        if (!cobranca) {
            return;
        }
        const grupo = cobranca.empates.find((e) => e.equipas.some((q) => q.equipaId === alvo.dataset.equipa));
        const indice = grupo.equipas.findIndex((q) => q.equipaId === alvo.dataset.equipa);
        const destino = indice + Number(alvo.dataset.sentido);
        if (destino < 0 || destino >= grupo.equipas.length) {
            return;
        }
        [grupo.equipas[indice], grupo.equipas[destino]] = [grupo.equipas[destino], grupo.equipas[indice]];
        desenharCobrancas();
        return;
    }

    if (alvo.dataset.cobrancaConfirmar) {
        const cobranca = (estado.cobrancas || []).find((c) => c.id === alvo.dataset.cobrancaConfirmar);
        if (!cobranca) {
            return;
        }
        // Uma lista só, com todos os grupos por ordem: o servidor volta a
        // arrumá-las dentro do seu grupo de pontos.
        const ordem = cobranca.empates.flatMap((e) => e.equipas.map((q) => q.equipaId));
        executarNoBotao(alvo, async () => {
            await api(`/api/ligas/${estado.ligaId}/cobrancas/${cobranca.id}/desempate`, {
                method: "POST",
                body: JSON.stringify({ ordem })
            });
            await recarregar();
            mostrarAlerta(`Desempate resolvido. "${cobranca.nome}" cobrada.`, "sucesso");
        });
        return;
    }

    if (alvo.dataset.desligarConta) {
        if (!confirm("Desligar a conta deste treinador? Deixa de ver a equipa e as dívidas dela.")) {
            return;
        }
        executar(async () => {
            await api(`/api/ligas/${estado.ligaId}/equipas/${alvo.dataset.desligarConta}/treinador/conta`,
                { method: "DELETE" });
            await recarregar();
            mostrarAlerta("Conta desligada.", "sucesso");
        });
    }
});

/* --------------------------------------------------------------- início --- */

async function iniciar() {
    const resposta = await fetch("/api/auth/estado");
    if (!resposta.ok) {
        window.location.href = "/login.html";
        return;
    }
    estado.gestor = await resposta.json();
    $("#gestor-nome").textContent = estado.gestor.nome;
    $("#barra-sessao").classList.remove("oculto");
    if (estado.gestor.admin) {
        $("#link-admin").classList.remove("oculto");
    }
    mostrarAvisoLicenca();
    if (!estado.gestor.podeCriarLigas) {
        // Conta sem permissão para criar ligas (normalmente uma conta que só
        // aceitou um convite de treinador). O servidor já recusa o pedido de
        // qualquer forma; isto só evita mostrar um formulário que ia falhar.
        $("#bloco-nova-liga").classList.add("oculto");
        $("#aviso-sem-permissao").classList.remove("oculto");
    }
    await carregarLigas();

    // Quem entra por um convite de treinador não gere liga nenhuma, e esta é a
    // página de quem gere. O que via era uma lista vazia com um aviso a dizer
    // que a conta não pode criar ligas — que, a quem só quer ver o que deve,
    // se lê como "não tens acesso a nada". O caminho para as dívidas era um
    // botão pequeno no cabeçalho, no meio de outros quatro.
    //
    // Só quem não gere nenhuma liga E não pode criar nenhuma: quem gere uma,
    // ou pode vir a criá-la, tem aqui o que precisa. Os administradores também
    // ficam de fora — a administração vive deste lado.
    //
    // replace() e não href: com href, o botão "voltar" trazia a pessoa de
    // novo para aqui e o redireccionamento mandava-a outra vez para lá.
    if (!estado.gestor.podeCriarLigas && !estado.gestor.admin && !estado.ligas.length) {
        window.location.replace("/minhas-dividas.html");
        return;
    }

    // A liga escolhida na linha de cima ainda não tem detalhe nenhum lido.
    await carregarDetalhe();
}

/* Os atalhos do placard e do "Para tratar": cada um leva ao separador onde a
   coisa se resolve, já com a jornada ou a equipa certa escolhida. */
document.addEventListener("click", (evento) => {
    const alvo = evento.target.closest("[data-ir-tab], [data-tratar-jornada], [data-tratar-divida], [data-tratar-desempate]");
    if (!alvo || !estado.detalhe) {
        return;
    }
    if (alvo.dataset.irTab) {
        selecionarTab(alvo.dataset.irTab);
    } else if (alvo.dataset.tratarJornada) {
        estado.jornadaId = alvo.dataset.tratarJornada;
        selecionarTab("jornadas");
        desenharJornadas(estado.detalhe.jornadas);
        desenharJornadaSelecionada();
    } else if (alvo.dataset.tratarDivida) {
        // carregarDividas() mantém a equipa escolhida se ela existir.
        estado.equipaDividaId = alvo.dataset.tratarDivida;
        selecionarTab("dividas");
    } else if (alvo.dataset.tratarDesempate) {
        const painel = $("#desempate-geral");
        if (painel) {
            painel.scrollIntoView({ behavior: "smooth", block: "start" });
        }
        return;
    }
    $(".separadores").scrollIntoView({ behavior: "smooth", block: "start" });
});

/* A zona do jantar grava-se logo, como os avisos por email: é uma escolha
   de desenho da tabela, sem nada que confirmar. */
$("#tabela-classificacao").addEventListener("change", (evento) => {
    if (evento.target.id === "liga-jornadas-oficiais") {
        guardarJornadasOficiais(evento.target);
        return;
    }
    if (evento.target.id !== "liga-zona-jantar") {
        return;
    }
    const campo = evento.target;
    campo.disabled = true;
    executar(async () => {
        try {
            await api(`/api/ligas/${estado.ligaId}`, {
                method: "PATCH",
                body: JSON.stringify({ zonaJantar: Number(campo.value) })
            });
            await recarregar();
            mostrarAlerta(Number(campo.value) ? "Zona do jantar guardada." : "Zona do jantar desligada.", "sucesso");
        } finally {
            campo.disabled = false;
        }
    });
});

/* As jornadas oficiais da época gravam-se ao sair do campo, como a zona. Vazio
   deixa de dizer (o servidor aceita 0 para isso). */
function guardarJornadasOficiais(campo) {
    const texto = campo.value.trim();
    const valor = texto === "" ? 0 : Number(texto);
    if (!Number.isInteger(valor) || valor < 0 || valor > 100) {
        mostrarAlerta("A época tem entre 1 e 100 jornadas oficiais.");
        return;
    }
    campo.disabled = true;
    executar(async () => {
        try {
            await api(`/api/ligas/${estado.ligaId}`, {
                method: "PATCH",
                body: JSON.stringify({ jornadasOficiais: valor })
            });
            await recarregar();
            mostrarAlerta(valor ? "Jornadas da época guardadas." : "Jornadas da época apagadas.", "sucesso");
        } finally {
            campo.disabled = false;
        }
    });
}

$("#btn-sair").addEventListener("click", () => {
    executar(async () => {
        await api("/api/auth/logout", { method: "POST" });
        window.location.href = "/login.html";
    });
});

selecionarTab("classificacao");
executar(async () => {
    try {
        await iniciar();
    } catch (erro) {
        if (!Carregamento.falhou(erro)) {
            throw erro;
        }
    }
});
