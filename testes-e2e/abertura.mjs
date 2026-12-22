// A abertura e os esqueletos, num browser a sério: a abertura aparece uma vez
// por sessão e sai sozinha, o esqueleto fica até os dados chegarem (e nunca o
// "Ainda sem ligas" a quem as tem), e uma leitura que falha diz-se.
//
// Precisa do Edge e da aplicação em localhost:8081, com o administrador do
// costume. Cria uma liga com três equipas.
//
//   node testes-e2e/abertura.mjs pasta/para/os/retratos
import { spawn } from "node:child_process";
import { writeFileSync, mkdtempSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";

const saida = process.argv[2];
const B = "http://localhost:8081";
const edge = process.env.EDGE || "C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe";
const espera = (ms) => new Promise((r) => setTimeout(r, ms));
const p = spawn(edge, ["--headless=new", "--remote-debugging-port=9336", `--user-data-dir=${mkdtempSync(join(tmpdir(), "edge-"))}`, "about:blank"]);
let alvo;
for (let i = 0; i < 40 && !alvo; i++) {
    await espera(300);
    try { alvo = (await (await fetch("http://127.0.0.1:9336/json")).json()).find((t) => t.type === "page"); } catch { /* ainda a arrancar */ }
}
const ws = new WebSocket(alvo.webSocketDebuggerUrl);
await new Promise((r) => { ws.onopen = r; });
let id = 0;
const pend = new Map();
const erros = [];
let atraso = 0;
let falhar = false;
ws.onmessage = (m) => {
    const d = JSON.parse(m.data);
    if (pend.has(d.id)) { pend.get(d.id)(d.result ?? d.error); pend.delete(d.id); }
    if (d.method === "Runtime.exceptionThrown") erros.push(d.params.exceptionDetails.exception?.description);
    if (d.method === "Fetch.requestPaused") {
        // As leituras de dados, atrasadas ou deitadas abaixo conforme o caso.
        const { requestId } = d.params;
        setTimeout(() => falhar
            ? cdp("Fetch.failRequest", { requestId, errorReason: "ConnectionFailed" })
            : cdp("Fetch.continueRequest", { requestId }), atraso);
    }
};
const cdp = (method, params = {}) => new Promise((r) => { const i = ++id; pend.set(i, r); ws.send(JSON.stringify({ id: i, method, params })); });
const av = async (e) => (await cdp("Runtime.evaluate", { expression: e, awaitPromise: true, returnByValue: true })).result?.value;
const ir = async (url, ms) => { await cdp("Page.navigate", { url: B + url }); await espera(ms); };
const foto = async (nome) => { if (saida) writeFileSync(join(saida, nome + ".png"), Buffer.from((await cdp("Page.captureScreenshot", { format: "png" })).data, "base64")); };
const ver = (s) => `(() => { const e = document.querySelector(${JSON.stringify(s)}); return !!e && e.getClientRects().length > 0; })()`;
let falhas = 0;
const certo = (nome, ok) => { console.log((ok ? "ok      " : "FALHOU  ") + nome); if (!ok) falhas++; };
const pedir = (metodo, url, corpo) => av(`(async () => {
    await fetch("/api/auth/estado");
    const t = decodeURIComponent((document.cookie.split("; ").find((c) => c.startsWith("XSRF-TOKEN=")) || "=").split("=")[1]);
    const r = await fetch("${url}", { method: "${metodo}", headers: { "Content-Type": "application/json", "X-XSRF-TOKEN": t }, body: ${JSON.stringify(JSON.stringify(corpo))} });
    return r.ok ? r.json().catch(() => ({})) : { erro: r.status, corpo: await r.text() }; })()`);

await cdp("Page.enable");
await cdp("Runtime.enable");
await cdp("Network.enable");
await cdp("Network.setBypassServiceWorker", { bypass: true });
await cdp("Emulation.setDeviceMetricsOverride", { width: 390, height: 844, deviceScaleFactor: 1, mobile: true });

await ir("/login.html", 700);
certo("a abertura aparece ao abrir", await av(ver(".abertura")));
await foto("1-abertura");
await espera(1600);
certo("e sai sozinha", !(await av(`!!document.querySelector(".abertura")`)));
await foto("2-login");
await ir("/login.html", 500);
certo("não se repete na mesma sessão", !(await av(`!!document.querySelector(".abertura")`)));

const entrou = await pedir("POST", "/api/auth/login", { email: "admin@teste.pt", password: "passwordsegura1" });
certo("entra", entrou && !entrou.erro);
await ir("/", 1500);
if ((await av(`fetch("/api/ligas").then((r) => r.json()).then((l) => l.length)`)) === 0) {
    certo("sem ligas, diz que não há", await av(ver("#sem-liga")) && !(await av(ver("#a-carregar"))));
}
const liga = await pedir("POST", "/api/ligas", { nome: "Liga da Abertura", maxEquipas: 10 });
for (const nome of ["Real Sofá", "Bairro Norte", "Os Sem Treino"]) {
    await pedir("POST", `/api/ligas/${liga.id}/equipas`, { nome, treinador: "Zé" });
}

atraso = 900;
await cdp("Fetch.enable", { patterns: ["/api/ligas*", "/api/minhas-*", "/api/publico/*"].map((u) => ({ urlPattern: `*${u}` })) });
await ir("/", 700);
certo("início: esqueleto enquanto carrega", await av(ver("#a-carregar")));
certo("início: sem 'Ainda sem ligas' a piscar", !(await av(ver("#sem-liga"))));
await foto("3-esqueleto-inicio");
await espera(5500);
certo("início: os dados tomam o lugar", !(await av(`!!document.querySelector("#a-carregar")`)) && await av(ver("#detalhe-liga")));
await foto("4-inicio");
await av(`document.querySelector("[data-liga]").click()`);
await espera(500);
certo("mudar de liga esbate a anterior", await av(`document.querySelector("#detalhe-liga").classList.contains("a-atualizar")`));
await espera(5500);
certo("e volta ao normal", !(await av(`document.querySelector("#detalhe-liga").classList.contains("a-atualizar")`)));
await ir("/minhas-dividas.html", 600);
certo("dívidas: esqueleto", await av(ver("#a-carregar")));
await foto("5-esqueleto-dividas");
await espera(1500);
certo("dívidas: sai", !(await av(`!!document.querySelector("#a-carregar")`)));
await ir("/minhas-ligas.html", 600);
certo("minhas ligas: esqueleto", await av(ver("#a-carregar")));
await espera(1500);
certo("minhas ligas: sem equipas, diz-se", await av(ver("#sem-liga")));
const equipa = await av(`fetch("/api/ligas/${liga.id}").then((r) => r.json()).then((d) => d.equipas[0].id)`);
await ir(`/equipa.html?vista=gestor&liga=${liga.id}&equipa=${equipa}`, 600);
certo("equipa: esqueleto", await av(ver("#a-carregar")));
await foto("6-esqueleto-equipa");
await espera(2500);
certo("equipa: os dados tomam o lugar", await av(ver("#equipa")) && !(await av(`!!document.querySelector("#a-carregar")`)));

atraso = 0;
falhar = true;
for (const pagina of ["/", "/minhas-ligas.html", "/minhas-dividas.html"]) {
    await ir(pagina, 1200);
    certo(`${pagina} sem resposta: oferece tentar outra vez`, await av(ver("#a-carregar button")) && !(await av(ver("#sem-liga"))));
}
await foto("7-falhou");
certo("sem mensagens do browser em inglês", !(await av(`document.body.innerText.includes("fetch")`)));
await cdp("Fetch.enable", { patterns: [{ urlPattern: "*/api/auth/estado" }] });
for (const pagina of ["/", "/minhas-ligas.html", "/minhas-dividas.html", `/equipa.html?vista=gestor&liga=${liga.id}&equipa=${equipa}`]) {
    await ir(pagina, 1000);
    certo(`${pagina.split("?")[0]} sem sessão legível: também`, await av(ver("#a-carregar button")));
}
falhar = false;
await av(`document.querySelector("#a-carregar button").click()`);
await espera(1500);
certo("tentar outra vez recarrega", !(await av(`!!document.querySelector("#a-carregar")`)));

// O link público: esqueleto, mas nunca a abertura, mesmo numa sessão nova.
const publico = await pedir("POST", `/api/ligas/${liga.id}/link-publico`, {});
atraso = 900;
await cdp("Fetch.enable", { patterns: [{ urlPattern: "*/api/publico/*" }] });
await av(`sessionStorage.clear()`);
await ir(`/l/${publico.codigo}`, 600);
certo("link público: esqueleto e sem abertura", await av(ver("#a-carregar")) && !(await av(`!!document.querySelector(".abertura")`)));
await espera(2000);
certo("link público: os dados tomam o lugar", await av(ver("#bloco-classificacao")) && !(await av(`!!document.querySelector("#a-carregar")`)));
await cdp("Fetch.disable");
await av(`sessionStorage.setItem("quota.abertura", Date.now() - 400)`);
await ir("/conta.html", 0);
await ir("/", 300);
certo("página nova a meio: a abertura continua", await av(`(() => { const a = document.querySelector(".abertura"); return !!a && parseFloat(a.style.getPropertyValue("--decorrido")) < -350; })()`));
await cdp("Emulation.setEmulatedMedia", { features: [{ name: "prefers-reduced-motion", value: "reduce" }] });
await av(`sessionStorage.clear()`);
await ir("/", 300);
certo("menos movimento: sem abertura", !(await av(`!!document.querySelector(".abertura")`)));
certo("sem erros de JavaScript", erros.length === 0);
if (erros.length) console.log(erros);
console.log(falhas ? `ABERTURA: ${falhas} FALHAS` : "ABERTURA: tudo certo");
process.exitCode = falhas ? 1 : 0;
ws.close();
p.kill();
