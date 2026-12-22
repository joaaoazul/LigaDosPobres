"use strict";

/* A abertura da aplicação e o fim dos carregamentos.

   Corre logo à entrada do <body>, antes do resto da página, para a abertura
   estar no primeiro desenho e não aparecer por cima do que já se via. Não
   atrasa nada: a página carrega e pede os dados por baixo dela.

   Uma vez por sessão do browser, que numa app instalada é uma vez por cada
   vez que se abre. Quem pediu menos movimento ao sistema não a vê, e quem só
   abriu o link público de uma liga também não. */
(() => {
    const CHAVE = "quota.abertura";
    const DURACAO = 1500; // o mesmo que o fim da saída em .abertura (styles.css)

    if (document.body.classList.contains("pagina-publica")
            || window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
        return;
    }

    /* Guarda-se a hora a que começou e não só que já se viu: quem não gere
       liga nenhuma entra pelo início e é levado para as dívidas a meio, e a
       página seguinte continua a abertura no ponto em que ia. */
    let decorrido = 0;
    try {
        const inicio = Number(window.sessionStorage.getItem(CHAVE));
        if (inicio) {
            decorrido = Date.now() - inicio;
        } else {
            window.sessionStorage.setItem(CHAVE, String(Date.now()));
        }
    } catch {
        return; // sem memória aparecia em todas as páginas: antes nenhuma
    }
    if (decorrido < 0 || decorrido >= DURACAO) {
        return;
    }

    const abertura = document.createElement("div");
    abertura.className = "abertura";
    abertura.setAttribute("aria-hidden", "true");
    abertura.style.setProperty("--decorrido", `${-decorrido}ms`);
    abertura.innerHTML = `
        <svg viewBox="0 0 32 32" focusable="false">
            <circle class="abertura-anel" cx="16" cy="16" r="12"/>
            <circle class="abertura-arco" cx="16" cy="16" r="12" pathLength="100" transform="rotate(-90 16 16)"/>
        </svg>
        <span>Quota</span>`;
    document.body.prepend(abertura);

    const tirar = () => abertura.remove();
    abertura.addEventListener("click", tirar);
    // Por tempo e não por animationend: se a animação não correr (separador em
    // segundo plano, folha de estilos que falhou), a abertura sai na mesma.
    window.setTimeout(tirar, DURACAO - decorrido);
})();

/* O esqueleto que cada página traz no HTML, em #a-carregar, até haver dados. */
const Carregamento = {
    pronto() {
        const esqueleto = document.getElementById("a-carregar");
        if (esqueleto) {
            esqueleto.remove();
        }
    },

    /* Falhou a primeira leitura: diz-se, e dá-se por onde tentar outra vez, em
       vez de deixar o esqueleto a prometer dados que não vêm. Devolve false
       se o esqueleto já saiu: aí o erro é de outra coisa, e é de quem chama. */
    falhou(erro) {
        const esqueleto = document.getElementById("a-carregar");
        if (!esqueleto) {
            return false;
        }
        esqueleto.className = "vazio";
        esqueleto.innerHTML = `
            <h2>Não deu para carregar</h2>
            <p>Vê se tens rede e tenta outra vez.</p>
            <button class="botao" type="button">Tentar outra vez</button>`;
        // O que o servidor explica vale mais do que o palpite da rede. Um
        // TypeError é o fetch a não chegar lá, e a mensagem dele vem em inglês.
        if (erro && erro.message && !(erro instanceof TypeError)) {
            esqueleto.querySelector("p").textContent = erro.message;
        }
        esqueleto.querySelector("button").addEventListener("click", () => window.location.reload());
        return true;
    },

    /* Uma leitura por cima do que já está no ecrã (mudar de liga): esbate o
       que é antigo, e só se demorar, para não piscar em cada toque. */
    async aAtualizar(elemento, acao) {
        elemento.classList.add("a-atualizar");
        elemento.setAttribute("aria-busy", "true");
        try {
            return await acao();
        } finally {
            elemento.classList.remove("a-atualizar");
            elemento.removeAttribute("aria-busy");
        }
    }
};
