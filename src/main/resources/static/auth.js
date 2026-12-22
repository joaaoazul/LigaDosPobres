"use strict";

/** Lê o token CSRF que o servidor deixou em cookie, para o reenviar no cabeçalho. */
function tokenCsrf() {
    const par = document.cookie.split("; ").find((c) => c.startsWith("XSRF-TOKEN="));
    return par ? decodeURIComponent(par.split("=").slice(1).join("=")) : null;
}

function mostrarErro(mensagem) {
    mostrarAlerta(mensagem, "erro");
}

/** "erro" é o estilo base da caixa; sucesso e aviso são variantes. */
function mostrarAlerta(mensagem, tipo) {
    const alerta = document.getElementById("alerta");
    alerta.textContent = mensagem;
    alerta.className = `alerta ${tipo === "erro" ? "" : tipo}`;
}

/**
 * Envia o formulário e, correndo bem, leva para a aplicação.
 *
 * <p>O `aoSucesso` existe para as páginas de recuperação: quem pede o link fica
 * na mesma página a ler uma mensagem, e quem acabou de redefinir a password vai
 * para o login e não para dentro, porque ainda não tem sessão nenhuma.
 */
async function submeter(caminho, corpo, form, aoSucesso) {
    // O botão é sempre o da forma que disparou o envio — não o primeiro da
    // página — para uma página com mais do que um formulário não desativar
    // o botão errado.
    const botao = (form || document.querySelector("form")).querySelector("button[type=submit]");
    botao.disabled = true;
    botao.classList.add("a-enviar");
    try {
        const cabecalhos = { "Content-Type": "application/json" };
        const token = tokenCsrf();
        if (token) {
            cabecalhos["X-XSRF-TOKEN"] = token;
        }

        const resposta = await fetch(caminho, {
            method: "POST",
            headers: cabecalhos,
            body: JSON.stringify(corpo)
        });

        if (resposta.ok) {
            if (aoSucesso) {
                // O corpo vai para quem o quiser ler — o formulário de
                // contacto usa-o para saber se o email chegou mesmo a sair.
                // Quem não o usa ignora o argumento, e quem responde sem
                // corpo nenhum passa null em vez de rebentar no json().
                aoSucesso(await resposta.json().catch(() => null));
            } else {
                window.location.href = "/";
            }
            return;
        }

        const erro = await resposta.json().catch(() => null);
        mostrarErro((erro && erro.mensagem) || "Não foi possível continuar.");
    } catch (erro) {
        mostrarErro("Não foi possível contactar o servidor.");
    } finally {
        botao.disabled = false;
        botao.classList.remove("a-enviar");
    }
}

// Uma primeira leitura garante que o cookie XSRF-TOKEN existe antes do POST.
fetch("/api/auth/estado").catch(() => {});
