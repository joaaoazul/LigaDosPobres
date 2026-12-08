"use strict";

/* O aviso de email por confirmar, no topo das páginas de quem tem conta.

   Fica num ficheiro à parte porque cada página tem o seu script e lê o
   estado da sessão à sua maneira; assim o aviso é igual em todas e não
   depende de nenhuma delas. Custa um pedido ao /api/auth/estado, que é
   barato e já vem fresco do servidor a cada pedido. */
(async () => {
    let gestor;
    try {
        const resposta = await fetch("/api/auth/estado");
        if (!resposta.ok) {
            return;
        }
        gestor = await resposta.json();
    } catch (e) {
        return;
    }
    if (!gestor || gestor.emailVerificado !== false) {
        return;
    }

    const aviso = document.createElement("div");
    aviso.className = "alerta aviso aviso-email";
    aviso.setAttribute("role", "status");

    const texto = document.createElement("span");
    texto.textContent = `Confirma o teu email (${gestor.email}): mandámos-te um link. `
        + "Até lá não recebes avisos de dívida por email.";
    aviso.appendChild(texto);

    const reenviar = document.createElement("button");
    reenviar.type = "button";
    reenviar.className = "botao-texto";
    reenviar.textContent = "Mandar outra vez";
    aviso.appendChild(reenviar);

    const corrigir = document.createElement("a");
    corrigir.href = "/conta.html#email";
    corrigir.textContent = "O email está errado?";
    aviso.appendChild(corrigir);

    reenviar.addEventListener("click", async () => {
        reenviar.disabled = true;
        try {
            const par = document.cookie.split("; ").find((c) => c.startsWith("XSRF-TOKEN="));
            const token = par ? decodeURIComponent(par.split("=").slice(1).join("=")) : "";
            const resposta = await fetch("/api/auth/email/reenviar", {
                method: "POST",
                headers: { "X-XSRF-TOKEN": token }
            });
            const envio = resposta.ok ? await resposta.json() : null;
            const frases = {
                ENVIADO: "Enviado. Vê também a pasta de spam.",
                JA_CONFIRMADO: "O teu email já está confirmado.",
                LIMITE_ATINGIDO: "Já mandámos vários há pouco. Espera uma hora e tenta outra vez.",
                FALHOU: "O email não saiu. Tenta outra vez daqui a nada."
            };
            reenviar.textContent = (envio && frases[envio.resultado]) || "Não foi possível enviar.";
        } catch (e) {
            reenviar.textContent = "Não foi possível contactar o servidor.";
        }
    });

    const topo = document.querySelector("header.topo");
    if (topo) {
        topo.insertAdjacentElement("afterend", aviso);
    }
})();
