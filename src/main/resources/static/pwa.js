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

/* Em cada página de quem tem sessão, volta a mandar ao servidor a subscrição
   de push deste aparelho, se houver. O browser pode renová-la sozinho (muda o
   endereço), e assim o servidor fica sempre com a de agora e com a conta que
   está aberta. É idempotente: o mesmo aparelho só atualiza a linha. */
window.addEventListener("load", async () => {
    if (!document.querySelector("header.topo") || !("serviceWorker" in navigator) || !("PushManager" in window)
            || !("Notification" in window) || Notification.permission !== "granted") {
        return;
    }
    try {
        const registo = await navigator.serviceWorker.ready;
        const subscricao = await registo.pushManager.getSubscription();
        if (!subscricao) {
            return;
        }
        const par = document.cookie.split("; ").find((c) => c.startsWith("XSRF-TOKEN="));
        const token = par ? decodeURIComponent(par.split("=").slice(1).join("=")) : "";
        await fetch("/api/push/subscricoes", {
            method: "POST",
            headers: { "Content-Type": "application/json", "X-XSRF-TOKEN": token },
            body: JSON.stringify(subscricao.toJSON())
        });
    } catch (e) {
        // Sem rede, ou push desligado no servidor: fica para a próxima página.
    }
});

/* O convite para instalar. O Chrome no Android guarda o evento até a página
   decidir mostrar o botão; quem quiser usa-o (a página da conta). */
window.quotaInstalar = null;
window.addEventListener("beforeinstallprompt", (evento) => {
    evento.preventDefault();
    window.quotaInstalar = evento;
    document.dispatchEvent(new Event("quota-pode-instalar"));
});
