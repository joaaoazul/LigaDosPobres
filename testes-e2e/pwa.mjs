// A PWA ponta a ponta: o service worker instala-se e controla as páginas, o
// manifest não tem erros e a app é instalável, e com o servidor em baixo o
// início e as dívidas abrem com o que ficou guardado (com a faixa "Sem rede"),
// uma página nunca vista mostra o offline.html, e sair apaga os dados.
//
// Precisa do Edge (é Chromium) e da aplicação em localhost:8081 com uma conta
// que tenha uma liga chamada "Liga do Café" com a equipa "Real Sofá". Desliga e
// volta a ligar a aplicação pelos comandos dados, por isso não corre sozinho
// numa CI:
//
//   QUOTA_PARAR="comando que pára a app" QUOTA_ARRANCAR="comando que a arranca" //     node testes-e2e/pwa.mjs email@da.conta pasta/para/os/retratos
import { spawn, execSync } from "node:child_process";
import { writeFileSync, mkdtempSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
const [,, email, saida] = process.argv;
const parar = process.env.QUOTA_PARAR, arrancar = process.env.QUOTA_ARRANCAR;
const edgeEnv = process.env.EDGE;
const B = "http://localhost:8081";
const edge = edgeEnv || "C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe";
const p = spawn(edge, ["--headless=new", "--remote-debugging-port=9335", `--user-data-dir=${mkdtempSync(join(tmpdir(), "edge-"))}`, "about:blank"]);
const espera = (ms) => new Promise(r => setTimeout(r, ms));
let alvo;
for (let i = 0; i < 40 && !alvo; i++) { await espera(300); try { alvo = (await (await fetch("http://127.0.0.1:9335/json")).json()).find(t => t.type === "page"); } catch {} }
const ws = new WebSocket(alvo.webSocketDebuggerUrl); await new Promise(r => ws.onopen = r);
let id = 0; const pend = new Map();
ws.onmessage = (m) => { const d = JSON.parse(m.data); if (d.id && pend.has(d.id)) { pend.get(d.id)(d.result ?? d.error); pend.delete(d.id); } };
const cdp = (method, params = {}) => new Promise(r => { const i = ++id; pend.set(i, r); ws.send(JSON.stringify({ id: i, method, params })); });
const ir = async (url, ms = 2500) => { await cdp("Page.navigate", { url: B + url }); await espera(ms); };
const av = async (expr) => { const r = await cdp("Runtime.evaluate", { expression: expr, awaitPromise: true, returnByValue: true }); return r.result ? r.result.value : r; };
const foto = async (nome) => { const r = await cdp("Page.captureScreenshot", { format: "png" }); writeFileSync(join(saida, nome + ".png"), Buffer.from(r.data, "base64")); };
const res = {};
await cdp("Page.enable");
await cdp("Emulation.setDeviceMetricsOverride", { width: 390, height: 844, deviceScaleFactor: 1, mobile: true });
await ir("/login.html");
res.login = await av(`(async () => { await fetch('/api/auth/estado'); const t = decodeURIComponent((document.cookie.split('; ').find(c => c.startsWith('XSRF-TOKEN='))||'=').split('=')[1]); return (await fetch('/api/auth/login', {method:'POST', headers:{'Content-Type':'application/json','X-XSRF-TOKEN':t}, body: JSON.stringify({email:'${email}', password:'passwordsegura1'})})).status; })()`);
await ir("/");
res.swPronto = await av(`navigator.serviceWorker.ready.then(r => !!r.active)`);
await ir("/", 3000);
res.controlada = await av(`!!navigator.serviceWorker.controller`);
await ir("/minhas-dividas.html");
await ir("/conta.html");
await ir("/", 3000);
res.manifest = await cdp("Page.getAppManifest");
res.manifest = { erros: res.manifest.errors, url: res.manifest.url };
res.instalavel = await cdp("Page.getInstallabilityErrors");
res.caches = await av(`(async () => { const o = {}; for (const k of await caches.keys()) { o[k] = (await (await caches.open(k)).keys()).map(r => new URL(r.url).pathname + new URL(r.url).search); } return o; })()`);
await foto("pwa-online");
// --------------------------------------------------- servidor em baixo
execSync(parar, { stdio: "inherit", shell: true });
await espera(2000);
await ir("/", 4000);
res.semRede = await av(`({ titulo: document.title, temLiga: document.body.innerText.includes('Liga do Café'), temEquipa: document.body.innerText.includes('Real Sofá'), aviso: (document.querySelector('.aviso-sem-rede')||{}).textContent || null })`);
await foto("pwa-sem-rede");
await ir("/minhas-dividas.html", 3000);
res.dividasSemRede = await av(`({ titulo: document.title, texto: document.body.innerText.slice(0, 160) })`);
await ir("/equipa.html?x=1", 3000);
res.paginaNuncaVista = await av(`document.title`);
await foto("pwa-nunca-vista");
// --------------------------------------------------- volta, e sair limpa
execSync(arrancar, { stdio: "inherit", shell: true });
await ir("/", 3000);
res.avisoDepois = await av(`!!document.querySelector('.aviso-sem-rede')`);
res.relogin = await av(`(async () => { await fetch('/api/auth/estado'); const t = decodeURIComponent((document.cookie.split('; ').find(c => c.startsWith('XSRF-TOKEN='))||'=').split('=')[1]); return (await fetch('/api/auth/login', {method:'POST', headers:{'Content-Type':'application/json','X-XSRF-TOKEN':t}, body: JSON.stringify({email:'${email}', password:'passwordsegura1'})})).status; })()`);
await ir("/", 3000);
res.dadosAntesDeSair = await av(`caches.open('quota-dados-v1').then(c => c.keys()).then(k => k.length)`);
res.sair = await av(`(async () => { const t = decodeURIComponent((document.cookie.split('; ').find(c => c.startsWith('XSRF-TOKEN='))||'=').split('=')[1]); const s = (await fetch('/api/auth/logout', {method:'POST', headers:{'X-XSRF-TOKEN':t}})).status; await new Promise(r => setTimeout(r, 800)); return { s, caches: await caches.keys() }; })()`);
delete res.caches;
const certo = res.login === 200 && res.controlada && res.manifest.erros.length === 0
    && res.instalavel.installabilityErrors.length === 0 && res.semRede.temLiga && res.semRede.temEquipa
    && res.semRede.aviso && res.paginaNuncaVista.startsWith("Sem rede") && !res.avisoDepois
    && res.dadosAntesDeSair > 0 && res.sair.s === 204 && !res.sair.caches.some(c => c.startsWith("quota-dados"));
console.log(JSON.stringify(res, null, 1));
console.log(certo ? "PWA: tudo certo" : "PWA: FALHOU");
process.exitCode = certo ? 0 : 1;
ws.close(); p.kill();
