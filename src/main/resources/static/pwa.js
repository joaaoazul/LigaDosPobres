"use strict";

/* A parte da PWA que corre em cada página: regista o service worker e avisa
   quando não há rede. Fica à parte do resto para ser igual em todas as
   páginas, as de entrada incluídas. */
(() => {
    if ("serviceWorker" in navigator) {
        window.addEventListener("load", () => {
            navigator.serviceWorker.register("/sw.js").catch(() => {
                // Sem service worker a aplicação funciona como sempre funcionou.
            });
        });
    }

    let aviso = null;
    const mostrarSemRede = () => {
        if (aviso || !document.body) {
            return;
        }
        aviso = document.createElement("div");
        aviso.className = "aviso-sem-rede";
        aviso.setAttribute("role", "status");
        aviso.textContent = "Sem rede. Estás a ver o que ficou guardado neste aparelho; "
            + "para alterar alguma coisa, espera pela rede.";
        document.body.prepend(aviso);
    };
    const esconderSemRede = () => {
        if (aviso) {
            aviso.remove();
            aviso = null;
        }
    };
    /* O navigator.onLine só sabe se o aparelho tem rede, não se o servidor
       responde. Uma pergunta ao /actuator/health, que o service worker nunca
       serve da cópia, diz se o que está no ecrã veio de lá ou da cópia. */
    const verificar = async () => {
        if (!navigator.onLine) {
            mostrarSemRede();
            return;
        }
        try {
            const controlo = new AbortController();
            const prazo = setTimeout(() => controlo.abort(), 5000);
            const resposta = await fetch("/actuator/health", { cache: "no-store", signal: controlo.signal });
            clearTimeout(prazo);
            if (resposta.ok) {
                esconderSemRede();
            } else {
                mostrarSemRede();
            }
        } catch (e) {
            mostrarSemRede();
        }
    };
    window.addEventListener("offline", mostrarSemRede);
    window.addEventListener("online", verificar);
    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", verificar);
    } else {
        verificar();
    }
})();

/* O convite para instalar. O Chrome no Android guarda o evento até a página
   decidir mostrar o botão; quem quiser usa-o (a página da conta). */
window.quotaInstalar = null;
window.addEventListener("beforeinstallprompt", (evento) => {
    evento.preventDefault();
    window.quotaInstalar = evento;
    document.dispatchEvent(new Event("quota-pode-instalar"));
});
