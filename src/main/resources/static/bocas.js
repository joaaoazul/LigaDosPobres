/* Bocas: a conversa de uma jornada fechada, entre o gestor e os treinadores
   da liga. O mesmo desenho na página do gestor e na dos treinadores; usa o
   api() de cada uma.

   Bocas.desenhar(contentor, ligaId, jornadaId)

   As páginas redesenham a jornada a cada alteração, por isso o que se está a
   escrever guarda-se aqui, por jornada, e volta ao sítio no desenho seguinte.
   A última conversa lida também fica, para não piscar enquanto chega a nova. */
(function () {
    const REACOES = { riso: "😂", fogo: "🔥", palmas: "👏", choro: "😭", palhaco: "🤡", olhos: "👀" };
    const MAXIMO = 280;
    const rascunhos = new Map();
    const conversas = new Map();

    const escapar = (valor) => String(valor ?? "").replace(/[&<>"']/g,
        (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);
    const caracteres = (valor) => [...valor].length;

    function quando(instante) {
        const segundos = Math.max(0, (Date.now() - new Date(instante).getTime()) / 1000);
        if (segundos < 60) return "agora";
        if (segundos < 3600) return `há ${Math.floor(segundos / 60)} min`;
        if (segundos < 86400) return `há ${Math.floor(segundos / 3600)} h`;
        return new Date(instante).toLocaleDateString("pt-PT", { day: "numeric", month: "short" });
    }

    function boca(b, podeEscrever) {
        const reacoes = b.reacoes.map((r) => `
            <button type="button" class="reacao ${r.minha ? "minha" : ""}" data-reagir="${r.codigo}" data-boca="${b.id}"
                    ${podeEscrever ? "" : "disabled"} aria-pressed="${r.minha}" aria-label="${r.codigo}, ${r.total}">
                <span aria-hidden="true">${REACOES[r.codigo] || ""}</span> ${r.total}
            </button>`).join("");
        const escolha = podeEscrever ? `
            <details class="reagir">
                <summary aria-label="Reagir">+</summary>
                <div class="escolha-reacoes">${Object.entries(REACOES).map(([codigo, emoji]) =>
                    `<button type="button" data-reagir="${codigo}" data-boca="${b.id}" aria-label="${codigo}">${emoji}</button>`).join("")}</div>
            </details>` : "";
        return `
            <li class="boca ${b.minha ? "minha" : ""}">
                <div class="boca-cabeca">
                    <strong>${escapar(b.autor)}</strong>
                    ${b.papel ? `<span class="boca-papel">${escapar(b.papel)}</span>` : ""}
                    <time datetime="${escapar(b.criadaEm)}">${quando(b.criadaEm)}</time>
                    ${b.podeApagar ? `<button type="button" class="ligacao-discreta boca-apagar" data-apagar-boca="${b.id}">Apagar</button>` : ""}
                </div>
                <p class="boca-texto">${escapar(b.texto)}</p>
                ${reacoes || escolha ? `<div class="boca-reacoes">${reacoes}${escolha}</div>` : ""}
            </li>`;
    }

    function pintar(contentor, conversa) {
        const { jornadaId } = contentor.dataset;
        const rascunho = rascunhos.get(jornadaId) || "";
        const lista = conversa.bocas.length
            ? `<ol class="lista-bocas">${conversa.bocas.map((b) => boca(b, conversa.podeEscrever)).join("")}</ol>`
            : `<p class="ajuda">Ainda ninguém mandou nenhuma boca sobre esta jornada.</p>`;
        const escrever = conversa.podeEscrever ? `
            <form class="escrever-boca" data-boca-form>
                <label class="oculto-visual" for="boca-${jornadaId}">A tua boca</label>
                <textarea id="boca-${jornadaId}" rows="2" maxlength="${MAXIMO * 2}" placeholder="Manda uma boca sobre esta jornada">${escapar(rascunho)}</textarea>
                <div class="escrever-boca-rodape">
                    <span class="contador-boca ${caracteres(rascunho) > MAXIMO ? "excedido" : ""}">${caracteres(rascunho)}/${MAXIMO}</span>
                    <span class="erro-boca" role="alert"></span>
                    <button class="botao pequeno primario" type="submit">Mandar</button>
                </div>
            </form>`
            : `<p class="ajuda">A liga terminou: as bocas ficam para ler.</p>`;
        contentor.innerHTML = `
            <h4 class="titulo-bocas">Bocas ${conversa.bocas.length ? `<span>${conversa.bocas.length}</span>` : ""}</h4>
            <p class="ajuda">Só o gestor e os treinadores desta liga as veem.</p>
            ${lista}
            ${escrever}`;
    }

    async function carregar(contentor) {
        const { ligaId, jornadaId } = contentor.dataset;
        try {
            const conversa = await api(`/api/bocas/${encodeURIComponent(ligaId)}/jornadas/${encodeURIComponent(jornadaId)}`);
            conversas.set(jornadaId, conversa);
            // Pode ter mudado de jornada entretanto, ou a pessoa estar a escrever.
            if (contentor.isConnected && contentor.dataset.jornadaId === jornadaId) {
                const ativo = document.activeElement && contentor.contains(document.activeElement) ? document.activeElement.id : null;
                pintar(contentor, conversa);
                if (ativo) {
                    const campo = document.getElementById(ativo);
                    if (campo) {
                        campo.focus();
                        campo.setSelectionRange && campo.setSelectionRange(campo.value.length, campo.value.length);
                    }
                }
            }
        } catch (e) {
            if (!conversas.has(jornadaId)) {
                contentor.innerHTML = `<p class="ajuda">Não foi possível carregar as bocas agora.</p>`;
            }
        }
    }

    function erro(contentor, mensagem) {
        const caixa = contentor.querySelector(".erro-boca");
        if (caixa) {
            caixa.textContent = mensagem;
        }
    }

    function ouvir(contentor) {
        if (contentor._bocasOuvidas) {
            return;
        }
        contentor._bocasOuvidas = true;
        const base = () => `/api/bocas/${encodeURIComponent(contentor.dataset.ligaId)}`;

        contentor.addEventListener("input", (evento) => {
            if (evento.target.tagName !== "TEXTAREA") return;
            rascunhos.set(contentor.dataset.jornadaId, evento.target.value);
            const n = caracteres(evento.target.value);
            const contador = contentor.querySelector(".contador-boca");
            contador.textContent = `${n}/${MAXIMO}`;
            contador.classList.toggle("excedido", n > MAXIMO);
        });

        contentor.addEventListener("keydown", (evento) => {
            // Ctrl+Enter ou Cmd+Enter manda; o Enter sozinho muda de linha.
            if (evento.target.tagName === "TEXTAREA" && evento.key === "Enter" && (evento.ctrlKey || evento.metaKey)) {
                evento.preventDefault();
                evento.target.form.requestSubmit();
            }
        });

        contentor.addEventListener("submit", async (evento) => {
            evento.preventDefault();
            const jornadaId = contentor.dataset.jornadaId;
            const campo = evento.target.querySelector("textarea");
            const texto = campo.value.trim();
            if (!texto) {
                erro(contentor, "Escreve alguma coisa.");
                return;
            }
            if (caracteres(texto) > MAXIMO) {
                erro(contentor, `No máximo ${MAXIMO} caracteres.`);
                return;
            }
            const botao = evento.target.querySelector("button[type=submit]");
            botao.disabled = true;
            try {
                await api(`${base()}/jornadas/${encodeURIComponent(jornadaId)}`, {
                    method: "POST", body: JSON.stringify({ texto })
                });
                rascunhos.delete(jornadaId);
                campo.value = "";
                await carregar(contentor);
            } catch (e) {
                botao.disabled = false;
                erro(contentor, e.message);
            }
        });

        contentor.addEventListener("click", async (evento) => {
            const reagir = evento.target.closest("[data-reagir]");
            const apagar = evento.target.closest("[data-apagar-boca]");
            try {
                if (reagir) {
                    reagir.disabled = true;
                    await api(`${base()}/bocas/${encodeURIComponent(reagir.dataset.boca)}/reacoes/${encodeURIComponent(reagir.dataset.reagir)}`,
                        { method: "PUT" });
                    await carregar(contentor);
                } else if (apagar && window.confirm("Apagar esta boca?")) {
                    await api(`${base()}/bocas/${encodeURIComponent(apagar.dataset.apagarBoca)}`, { method: "DELETE" });
                    await carregar(contentor);
                }
            } catch (e) {
                if (reagir) reagir.disabled = false;
                erro(contentor, e.message);
            }
        });
    }

    function desenhar(contentor, ligaId, jornadaId) {
        if (!contentor) {
            return;
        }
        contentor.dataset.ligaId = ligaId;
        contentor.dataset.jornadaId = jornadaId;
        ouvir(contentor);
        if (conversas.has(jornadaId)) {
            pintar(contentor, conversas.get(jornadaId));
        } else {
            contentor.innerHTML = `<h4 class="titulo-bocas">Bocas</h4><div class="a-carregar"><div class="linha-esqueleto"><i></i></div><div class="linha-esqueleto"><i></i></div><span class="so-leitor">A carregar</span></div>`;
        }
        carregar(contentor);
    }

    window.Bocas = { desenhar };
})();
