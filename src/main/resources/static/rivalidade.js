/* Frente a frente: duas equipas da mesma liga, o confronto direto jornada a
   jornada. O mesmo desenho na página do gestor, na do treinador e na página
   pública; cada uma diz de onde vêm as equipas e a que endereço perguntar.

   Rivalidade.desenhar(contentor, {
       equipas: [{ chave, nome }],     // chave: o id, ou o nome na página pública
       url: (a, b) => "...",           // o pedido, com as duas chaves
       a, b                            // as escolhidas à partida (opcional)
   })

   A escolha fica guardada no próprio contentor: as páginas redesenham tudo a
   cada alteração, e quem estava a ver o Bairro contra o Real Sofá não pode
   voltar ao par de origem a cada pagamento marcado. */
(function () {
    const escapar = (valor) => String(valor ?? "").replace(/[&<>"']/g,
        (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);

    const plural = (n, um, varios) => `${n} ${n === 1 ? um : varios}`;

    function opcoes(equipas, escolhida) {
        return equipas.map((e) => `<option value="${escapar(e.chave)}" ${e.chave === escolhida ? "selected" : ""}>${escapar(e.nome)}</option>`).join("");
    }

    function resultado(f) {
        if (!f.jornadas) {
            return `<p class="ajuda">Ainda não jogaram nenhuma jornada fechada uma contra a outra.</p>`;
        }
        const factos = [`Pontos nos duelos: <strong class="numero">${f.pontosA}</strong> a <strong class="numero">${f.pontosB}</strong>`];
        if (f.maiorVitoriaA) {
            factos.push(`Maior vitória de ${escapar(f.equipaA)}: ${plural(f.maiorVitoriaA.diferenca, "ponto", "pontos")} na ${escapar(f.maiorVitoriaA.jornada)}`);
        }
        if (f.maiorVitoriaB) {
            factos.push(`Maior vitória de ${escapar(f.equipaB)}: ${plural(f.maiorVitoriaB.diferenca, "ponto", "pontos")} na ${escapar(f.maiorVitoriaB.jornada)}`);
        }
        if (f.serie) {
            const quem = f.serie.quem === "A" ? f.equipaA : f.equipaB;
            factos.push(f.serie.jornadas === 1
                ? `${escapar(quem)} ganhou o último duelo`
                : `${escapar(quem)} ganhou os últimos ${f.serie.jornadas} duelos`);
        }
        // Os últimos dez duelos, do mais antigo para o mais recente.
        const duelos = f.duelos.slice(-10).map((d) => {
            const classe = d.vencedor === "A" ? "ganhou-a" : d.vencedor === "B" ? "ganhou-b" : "empate";
            return `<li class="${classe}" title="${escapar(d.jornada)}: ${d.pontosA} a ${d.pontosB}">
                <span class="duelo-bloco"></span><span class="duelo-jornada">${escapar(d.jornada)}</span></li>`;
        }).join("");
        return `
            <div class="rival-placar">
                <div class="rival-lado">
                    <span class="rival-nome lado-a">${escapar(f.equipaA)}</span>
                    <strong class="numero">${f.vitoriasA}</strong>
                </div>
                <div class="rival-meio">${f.empates ? plural(f.empates, "empate", "empates") : "&ndash;"}</div>
                <div class="rival-lado direita">
                    <strong class="numero">${f.vitoriasB}</strong>
                    <span class="rival-nome lado-b">${escapar(f.equipaB)}</span>
                </div>
            </div>
            <p class="ajuda rival-legenda">${plural(f.jornadas, "jornada", "jornadas")} frente a frente: ganha quem fez mais pontos.</p>
            <ol class="rival-duelos" aria-label="Os últimos duelos">${duelos}</ol>
            <ul class="rival-factos">${factos.map((x) => `<li>${x}</li>`).join("")}</ul>`;
    }

    async function atualizar(contentor) {
        const { url } = contentor._rivalidade;
        const a = contentor.dataset.a;
        const b = contentor.dataset.b;
        const caixa = contentor.querySelector(".rival-resultado");
        if (a === b) {
            caixa.innerHTML = `<p class="ajuda">Escolhe duas equipas diferentes.</p>`;
            return;
        }
        try {
            const resposta = await fetch(url(a, b));
            if (!resposta.ok) {
                throw new Error();
            }
            // Pode ter mudado entretanto: só desenha se ainda for o mesmo par.
            if (contentor.dataset.a === a && contentor.dataset.b === b) {
                caixa.innerHTML = resultado(await resposta.json());
            }
        } catch (e) {
            caixa.innerHTML = `<p class="ajuda">Não foi possível comparar as equipas agora.</p>`;
        }
    }

    function desenhar(contentor, { equipas, url, a, b }) {
        if (!contentor) {
            return;
        }
        if (equipas.length < 2) {
            contentor.classList.add("oculto");
            contentor.innerHTML = "";
            return;
        }
        const existe = (chave) => equipas.some((e) => e.chave === chave);
        const primeira = existe(contentor.dataset.a) ? contentor.dataset.a : (existe(a) ? a : equipas[0].chave);
        let segunda = existe(contentor.dataset.b) ? contentor.dataset.b : (existe(b) ? b : null);
        if (!segunda || segunda === primeira) {
            segunda = equipas.find((e) => e.chave !== primeira).chave;
        }
        contentor.dataset.a = primeira;
        contentor.dataset.b = segunda;
        contentor._rivalidade = { url };
        contentor.classList.remove("oculto");
        contentor.innerHTML = `
            <h3 class="titulo-seccao">Frente a frente</h3>
            <div class="rival-escolha">
                <label class="oculto-visual" for="${contentor.id}-a">Primeira equipa</label>
                <select id="${contentor.id}-a" data-rival="a">${opcoes(equipas, primeira)}</select>
                <span class="rival-contra">contra</span>
                <label class="oculto-visual" for="${contentor.id}-b">Segunda equipa</label>
                <select id="${contentor.id}-b" data-rival="b">${opcoes(equipas, segunda)}</select>
            </div>
            <div class="rival-resultado" aria-live="polite"></div>`;
        if (!contentor._rivalidadeOuvido) {
            contentor._rivalidadeOuvido = true;
            contentor.addEventListener("change", (evento) => {
                const lado = evento.target.dataset && evento.target.dataset.rival;
                if (lado) {
                    contentor.dataset[lado] = evento.target.value;
                    atualizar(contentor);
                }
            });
        }
        atualizar(contentor);
    }

    window.Rivalidade = { desenhar };
})();
