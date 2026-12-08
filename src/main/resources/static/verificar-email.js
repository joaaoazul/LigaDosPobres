"use strict";

/* Confirma logo ao abrir: o link do email já é o clique. É um POST e não um
   GET de propósito, para um antivírus que abra os links do email para os ver
   não confirmar a conta por quem nunca lá carregou. Esse leitor não corre
   JavaScript; uma pessoa no browser corre. */
(async () => {
    const codigo = new URLSearchParams(window.location.search).get("codigo");
    const estado = document.getElementById("a-confirmar");

    if (!codigo) {
        estado.classList.add("oculto");
        mostrarErro("Falta o código. Abre o link tal como ele veio no email.");
        return;
    }

    try {
        // auth.js já pediu o estado, mas pode ainda não ter chegado: sem o
        // cookie do token CSRF o POST é recusado.
        if (!tokenCsrf()) {
            await fetch("/api/auth/estado").catch(() => {});
        }
        const resposta = await fetch("/api/auth/email/confirmar", {
            method: "POST",
            headers: { "Content-Type": "application/json", "X-XSRF-TOKEN": tokenCsrf() || "" },
            body: JSON.stringify({ codigo })
        });
        estado.classList.add("oculto");
        if (resposta.ok) {
            mostrarAlerta("Email confirmado. Obrigado!", "sucesso");
            return;
        }
        const erro = await resposta.json().catch(() => null);
        mostrarErro((erro && erro.mensagem) || "Não foi possível confirmar o email.");
    } catch (e) {
        estado.classList.add("oculto");
        mostrarErro("Não foi possível contactar o servidor.");
    }
})();
