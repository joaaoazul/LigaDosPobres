"use strict";

/* O service worker do Quota.

   O que faz: deixa a aplicação abrir sem rede, a mostrar a última versão de
   cada página e de cada leitura da API que este aparelho já viu. Não deixa
   alterar nada sem rede: só guarda pedidos GET.

   Rede primeiro, sempre. Com rede, a pessoa vê o que o servidor diz agora e a
   cópia só é atualizada; a cópia só aparece quando a rede falha. Assim um
   deploy nunca deixa ninguém preso a JavaScript antigo, que era o risco de
   servir primeiro o que está guardado.

   As cópias da API são dados de uma conta (dívidas, ligas). Apagam-se ao
   entrar, ao sair, ao mudar de password ou de email, e sempre que o servidor
   responde 401, para um telemóvel partilhado nunca mostrar sem rede o que era
   da conta anterior. */
// Mudar o que fica guardado ou como: subir a VERSAO, para os aparelhos
// deitarem fora as cópias velhas.

const VERSAO = "v1";
const CASCA = "quota-casca-" + VERSAO;
const DADOS = "quota-dados-" + VERSAO;

/* Só o que é igual para toda a gente: as páginas com sessão não se guardam na
   instalação, porque quem instala pode nem ter entrado ainda e o servidor
   respondia com o login. */
const CASCA_INICIAL = [
    "/offline.html",
    "/styles.css",
    "/fontes/outfit.woff2",
    "/fontes/outfit-ext.woff2",
    "/fontes/jetbrains-mono.woff2",
    "/icones/quota-192.png"
];

/* Pedidos que mudam de quem é a sessão: depois deles, as cópias de dados não
   são de ninguém. */
const MUDAM_A_SESSAO = [
    "/api/auth/login", "/api/auth/logout", "/api/auth/registo", "/api/auth/registo-treinador",
    "/api/auth/password", "/api/auth/email", "/api/auth/recuperar/confirmar"
];

self.addEventListener("install", (evento) => {
    evento.waitUntil(caches.open(CASCA).then((c) => c.addAll(CASCA_INICIAL)));
    self.skipWaiting();
});

self.addEventListener("activate", (evento) => {
    evento.waitUntil((async () => {
        const nomes = await caches.keys();
        await Promise.all(nomes
            .filter((n) => n.startsWith("quota-") && n !== CASCA && n !== DADOS)
            .map((n) => caches.delete(n)));
        await self.clients.claim();
    })());
});

self.addEventListener("message", (evento) => {
    if (evento.data === "esquecer-dados") {
        evento.waitUntil(caches.delete(DADOS));
    }
});

self.addEventListener("fetch", (evento) => {
    const pedido = evento.request;
    const url = new URL(pedido.url);
    if (url.origin !== self.location.origin) {
        return;
    }

    if (pedido.method !== "GET") {
        if (MUDAM_A_SESSAO.includes(url.pathname)) {
            evento.waitUntil(caches.delete(DADOS));
        }
        // Quem sai da conta deixa de receber notificações neste aparelho:
        // num telemóvel emprestado, as dívidas de outra pessoa não podem
        // continuar a aparecer no ecrã. O servidor dá pela subscrição morta
        // no envio seguinte e apaga-a.
        if (url.pathname === "/api/auth/logout") {
            evento.waitUntil(self.registration.pushManager.getSubscription()
                .then((s) => s && s.unsubscribe())
                .catch(() => {}));
        }
        return;
    }

    if (nuncaGuardar(url.pathname)) {
        return;
    }

    const ficheiroFixo = url.pathname.startsWith("/fontes/") || url.pathname.startsWith("/icones/");
    if (ficheiroFixo) {
        evento.respondWith(guardadoPrimeiro(pedido));
        return;
    }

    const dados = url.pathname.startsWith("/api/");
    evento.respondWith(redePrimeiro(evento, pedido, dados ? DADOS : CASCA, pedido.mode === "navigate"));
});

/* Fora da cópia, sempre da rede:
   - a autenticação e a saúde do servidor. A exceção é o /api/auth/estado, que
     é a primeira coisa que cada página pede: sem a cópia dele nenhuma página
     abria sem rede. Não há perigo de uma sessão "guardada" fingir que está
     dentro: a cópia apaga-se ao sair, ao entrar e a qualquer 401, e sem rede
     não se consegue fazer nada com ela;
   - os convites, que trazem códigos que valem por uma credencial;
   - a administração, que não tem nada para ver sem rede.
   Não se usa o Cache-Control para isto: o Spring Security põe no-store em
   todas as respostas, o CSS incluído, por isso não distingue nada. */
function nuncaGuardar(caminho) {
    return (caminho.startsWith("/api/auth/") && caminho !== "/api/auth/estado")
        || caminho.startsWith("/actuator/")
        || caminho.startsWith("/api/admin/")
        || caminho.includes("/convites");
}

// ------------------------------------------------------------ push ---

/* A mensagem chega cifrada e o browser já a entrega decifrada: um JSON com
   titulo, texto, url e etiqueta. A etiqueta faz uma notificação nova da mesma
   dívida substituir a anterior em vez de se empilharem. */
self.addEventListener("push", (evento) => {
    let dados = {};
    try {
        dados = evento.data ? evento.data.json() : {};
    } catch (e) {
        dados = { texto: evento.data ? evento.data.text() : "" };
    }
    evento.waitUntil(self.registration.showNotification(dados.titulo || "Quota", {
        body: dados.texto || "",
        icon: "/icones/quota-192.png",
        badge: "/icones/quota-badge.png",
        tag: dados.etiqueta || undefined,
        renotify: Boolean(dados.etiqueta),
        lang: "pt-PT",
        data: { url: dados.url || "/" }
    }));
});

/* Tocar na notificação abre a página dela, numa janela do Quota que já
   esteja aberta se houver, para não acumular separadores. */
self.addEventListener("notificationclick", (evento) => {
    evento.notification.close();
    const destino = new URL((evento.notification.data && evento.notification.data.url) || "/",
        self.location.origin).href;
    evento.waitUntil((async () => {
        const janelas = await self.clients.matchAll({ type: "window", includeUncontrolled: true });
        for (const janela of janelas) {
            if (new URL(janela.url).origin === self.location.origin && "focus" in janela) {
                await janela.focus();
                return janela.navigate ? janela.navigate(destino) : undefined;
            }
        }
        return self.clients.openWindow(destino);
    })());
});

async function guardadoPrimeiro(pedido) {
    const guardado = await caches.match(pedido);
    if (guardado) {
        return guardado;
    }
    const resposta = await fetch(pedido);
    if (resposta.ok) {
        const copia = resposta.clone();
        caches.open(CASCA).then((c) => c.put(pedido, copia));
    }
    return resposta;
}

async function redePrimeiro(evento, pedido, cache, navegacao) {
    try {
        const resposta = await fetch(pedido);
        if (resposta.status === 401) {
            evento.waitUntil(caches.delete(DADOS));
        } else if (podeGuardar(resposta)) {
            const copia = resposta.clone();
            evento.waitUntil(caches.open(cache).then((c) => c.put(pedido, copia)));
        }
        return resposta;
    } catch (semRede) {
        const guardado = await caches.match(pedido, { ignoreVary: true });
        if (guardado) {
            return guardado;
        }
        if (navegacao) {
            const offline = await caches.match("/offline.html");
            if (offline) {
                return offline;
            }
        }
        throw semRede;
    }
}

/* Só respostas boas, da própria página pedida: um redireccionamento para o
   login não é uma cópia da página. */
function podeGuardar(resposta) {
    return resposta.ok && !resposta.redirected && resposta.type === "basic";
}
