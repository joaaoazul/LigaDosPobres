"use strict";

document.getElementById("form-password").addEventListener("submit", (evento) => {
    evento.preventDefault();

    const nova = document.getElementById("nova").value;

    // Comparado aqui e não no servidor: a repetição existe para apanhar uma gralha
    // de quem escreve, e o servidor não tem nada que saber que ela existiu.
    if (nova !== document.getElementById("repetir").value) {
        mostrarErro("As duas passwords novas não são iguais.");
        return;
    }

    submeter("/api/auth/password", {
        atual: document.getElementById("atual").value,
        nova: nova
    }, evento.target);
});

/* Distinto de submeter(): fica nesta página em vez de ir para "/" (aqui não
   há sessão nova a começar), e o botão que desativa é o desta forma — o
   submeter() partilhado agarra sempre o primeiro botão de submissão da
   página, que já não é este se houver dois formulários. */
document.getElementById("form-ligar-treinador").addEventListener("submit", (evento) => {
    evento.preventDefault();

    const botao = evento.target.querySelector("button[type=submit]");
    botao.disabled = true;

    (async () => {
        try {
            const cabecalhos = { "Content-Type": "application/json" };
            const token = tokenCsrf();
            if (token) {
                cabecalhos["X-XSRF-TOKEN"] = token;
            }

            const resposta = await fetch("/api/auth/treinador/ligar", {
                method: "POST",
                headers: cabecalhos,
                body: JSON.stringify({ codigo: document.getElementById("codigo-treinador").value.trim() })
            });

            if (resposta.ok) {
                window.location.href = "/minhas-dividas.html";
                return;
            }

            const erro = await resposta.json().catch(() => null);
            mostrarErro((erro && erro.mensagem) || "Não foi possível ligar o convite.");
        } catch (erro) {
            mostrarErro("Não foi possível contactar o servidor.");
        } finally {
            botao.disabled = false;
        }
    })();
});

/* Os avisos de dívida por email. Aparece a qualquer conta, mesmo a um gestor
   que não treina nada: perguntar antes se treina custava um pedido que, com a
   licença expirada, o servidor recusa, e era precisamente aí que a secção
   ficava escondida a quem a precisa. */
(async () => {
    const caixa = document.getElementById("recebe-avisos");
    try {
        const resposta = await fetch("/api/auth/avisos");
        const avisos = resposta.ok ? await resposta.json() : null;
        if (!avisos) {
            return;
        }
        caixa.checked = avisos.recebeAvisos;
        document.getElementById("seccao-avisos").classList.remove("oculto");
    } catch (erro) {
        // Sem a secção a página continua a servir para o resto.
        return;
    }

    caixa.addEventListener("change", async () => {
        const receber = caixa.checked;
        caixa.disabled = true;
        try {
            const cabecalhos = { "Content-Type": "application/json" };
            const token = tokenCsrf();
            if (token) {
                cabecalhos["X-XSRF-TOKEN"] = token;
            }
            const resposta = await fetch("/api/auth/avisos", {
                method: "PUT",
                headers: cabecalhos,
                body: JSON.stringify({ recebeAvisos: receber })
            });
            if (!resposta.ok) {
                throw new Error();
            }
            mostrarAlerta(receber ? "Vais receber os avisos por email." : "Deixas de receber avisos por email.",
                "sucesso");
        } catch (erro) {
            caixa.checked = !receber;
            mostrarErro("Não foi possível guardar. Tenta outra vez.");
        } finally {
            caixa.disabled = false;
        }
    });
})();

/* O email da conta: mostra se está confirmado e deixa corrigi-lo. Existe
   sobretudo para quem se enganou a escrevê-lo no registo e nunca recebeu o
   link: sem isto, precisava do suporte para uma coisa que resolve sozinho. */
(async () => {
    const seccao = document.getElementById("email");
    const mostrar = (gestor) => {
        document.getElementById("email-atual").textContent = gestor.email;
        document.getElementById("email-estado").textContent = gestor.emailVerificado
            ? "(confirmado)"
            : "(por confirmar: vê a caixa de correio, e a pasta de spam)";
    };
    try {
        const resposta = await fetch("/api/auth/estado");
        if (!resposta.ok) {
            return;
        }
        mostrar(await resposta.json());
        seccao.classList.remove("oculto");
    } catch (e) {
        return;
    }

    document.getElementById("form-email").addEventListener("submit", async (evento) => {
        evento.preventDefault();
        const botao = evento.target.querySelector("button[type=submit]");
        botao.disabled = true;
        try {
            const cabecalhos = { "Content-Type": "application/json" };
            const token = tokenCsrf();
            if (token) {
                cabecalhos["X-XSRF-TOKEN"] = token;
            }
            const novo = document.getElementById("email-novo").value.trim();
            const resposta = await fetch("/api/auth/email", {
                method: "POST",
                headers: cabecalhos,
                body: JSON.stringify({ email: novo, password: document.getElementById("email-password").value })
            });
            if (!resposta.ok) {
                const erro = await resposta.json().catch(() => null);
                mostrarErro((erro && erro.mensagem) || "Não foi possível mudar o email.");
                return;
            }
            const envio = await resposta.json();
            evento.target.reset();
            const estado = await fetch("/api/auth/estado");
            if (estado.ok) {
                mostrar(await estado.json());
            }
            mostrarAlerta(envio.resultado === "ENVIADO"
                ? `Email mudado. Mandámos um link para ${novo}.`
                : "Email mudado, mas o link não saiu. Pede outro no aviso do topo daqui a pouco.",
            envio.resultado === "ENVIADO" ? "sucesso" : "aviso");
        } catch (e) {
            mostrarErro("Não foi possível contactar o servidor.");
        } finally {
            botao.disabled = false;
        }
    });
})();

/* Instalar a aplicação. Só aparece a quem ainda não a abriu instalada: no
   Android com o botão (o evento chega pelo pwa.js), no iPhone com as
   instruções, porque o Safari não deixa instalar a partir da página. */
(() => {
    const instalada = window.matchMedia("(display-mode: standalone)").matches
        || window.navigator.standalone === true;
    if (instalada) {
        return;
    }
    const seccao = document.getElementById("instalar");
    const botao = document.getElementById("btn-instalar");

    const mostrarBotao = () => {
        seccao.classList.remove("oculto");
        botao.classList.remove("oculto");
    };
    if (window.quotaInstalar) {
        mostrarBotao();
    }
    document.addEventListener("quota-pode-instalar", mostrarBotao);

    if (/iphone|ipad|ipod/i.test(navigator.userAgent)) {
        seccao.classList.remove("oculto");
        document.getElementById("instalar-iphone").classList.remove("oculto");
    }

    botao.addEventListener("click", async () => {
        const convite = window.quotaInstalar;
        if (!convite) {
            return;
        }
        convite.prompt();
        const escolha = await convite.userChoice;
        window.quotaInstalar = null;
        if (escolha.outcome === "accepted") {
            seccao.classList.add("oculto");
        }
    });
})();

/* As notificações push neste aparelho. Ligar pede autorização ao browser,
   subscreve com a chave do servidor e manda a subscrição; desligar faz o
   contrário. O estado vem sempre do próprio browser: é ele que sabe se este
   aparelho está subscrito. */
(async () => {
    const seccao = document.getElementById("notificacoes");
    const estado = document.getElementById("notificacoes-estado");
    const botao = document.getElementById("btn-notificacoes");

    let servidor;
    try {
        const resposta = await fetch("/api/push/chave");
        servidor = resposta.ok ? await resposta.json() : null;
    } catch (e) {
        servidor = null;
    }
    if (!servidor || !servidor.ligado) {
        return;
    }
    seccao.classList.remove("oculto");

    const suporta = "serviceWorker" in navigator && "PushManager" in window && "Notification" in window;
    if (!suporta) {
        estado.textContent = /iphone|ipad|ipod/i.test(navigator.userAgent)
            ? "No iPhone, primeiro instala o Quota no ecrã principal (ver abaixo) e liga as notificações a partir da app instalada."
            : "Este browser não recebe notificações.";
        return;
    }

    const chave = Uint8Array.from(atob(servidor.chave.replace(/-/g, "+").replace(/_/g, "/")), (c) => c.charCodeAt(0));
    const cabecalhos = () => {
        const c = { "Content-Type": "application/json" };
        const token = tokenCsrf();
        if (token) {
            c["X-XSRF-TOKEN"] = token;
        }
        return c;
    };

    const mostrar = async () => {
        const registo = await navigator.serviceWorker.ready;
        const subscricao = await registo.pushManager.getSubscription();
        botao.classList.remove("oculto");
        if (Notification.permission === "denied") {
            estado.textContent = "Bloqueaste as notificações deste site. Para as receberes, autoriza-as nas definições do browser.";
            botao.classList.add("oculto");
        } else if (subscricao) {
            estado.textContent = "Ligadas neste aparelho.";
            botao.textContent = "Desligar neste aparelho";
            botao.className = "botao";
        } else {
            estado.textContent = "Desligadas neste aparelho.";
            botao.textContent = "Ligar notificações";
            botao.className = "botao primario";
        }
        return subscricao;
    };

    botao.addEventListener("click", async () => {
        botao.disabled = true;
        try {
            const registo = await navigator.serviceWorker.ready;
            const atual = await registo.pushManager.getSubscription();
            if (atual) {
                await fetch("/api/push/subscricoes", {
                    method: "DELETE", headers: cabecalhos(), body: JSON.stringify({ endpoint: atual.endpoint })
                }).catch(() => {});
                await atual.unsubscribe();
                mostrarAlerta("Notificações desligadas neste aparelho.", "sucesso");
            } else {
                if (await Notification.requestPermission() !== "granted") {
                    mostrarErro("Sem autorização do browser não há notificações.");
                    return;
                }
                const nova = await registo.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: chave });
                const resposta = await fetch("/api/push/subscricoes", {
                    method: "POST", headers: cabecalhos(), body: JSON.stringify(nova.toJSON())
                });
                if (!resposta.ok) {
                    await nova.unsubscribe();
                    const erro = await resposta.json().catch(() => null);
                    mostrarErro((erro && erro.mensagem) || "Não foi possível ligar as notificações.");
                    return;
                }
                mostrarAlerta("Notificações ligadas neste aparelho.", "sucesso");
            }
        } catch (e) {
            mostrarErro("Não foi possível mudar as notificações. Tenta outra vez.");
        } finally {
            botao.disabled = false;
            await mostrar();
        }
    });

    await mostrar();
})();
