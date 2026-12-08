// As partes puras do exportar-png.js (nomes de ficheiro, ordenação, notas),
// sem browser: o desenho em si verifica-se a olho, ver LEIA-ME.md.
//     node testes-e2e/exportar-png.test.mjs
import { readFileSync } from "node:fs";
import vm from "node:vm";
const codigo = readFileSync(new URL("../src/main/resources/static/exportar-png.js", import.meta.url), "utf8");
const ctx = { document: {}, URL, setTimeout, console };
vm.createContext(ctx);
vm.runInContext(codigo + "\nthis.pngNomeFicheiro = pngNomeFicheiro; this.exportarGeralPng = exportarGeralPng; this.exportarJornadaPng = exportarJornadaPng;", ctx);
vm.runInContext("exportarClassificacaoPng = async (p) => { this.__p = p; }", ctx);
let falhas = 0;
const igual = (n, a, b) => { const ok = JSON.stringify(a) === JSON.stringify(b); if (!ok) falhas++; console.log(ok ? "ok " : "FALHA", n, ok ? "" : JSON.stringify(a) + " != " + JSON.stringify(b)); };
igual("nome com acentos", ctx.pngNomeFicheiro("Liga do Bairro – Jornada 5 (treino)"), "liga-do-bairro-jornada-5-treino");
igual("nome só símbolos", ctx.pngNomeFicheiro("€€€"), "classificacao");
igual("nome vazio", ctx.pngNomeFicheiro(""), "classificacao");
igual("nome traiçoeiro", ctx.pngNomeFicheiro("../../etc/passwd"), "etc-passwd");
await ctx.exportarGeralPng("L", [{ posicao: 1, equipa: "A", pontos: 5, estado: "ATIVA" }, { posicao: 2, equipa: "B", pontos: 9, estado: "DESISTENTE" }],
    [{ numero: 1, estado: "FECHADA" }, { numero: 2, estado: "ABERTA" }], null);
igual("nota com jornada aberta", ctx.__p.nota, "Inclui a jornada 2, ainda aberta");
igual("desistente do gestor", ctx.__p.linhas.map(l => l.desistente), [false, true]);
await ctx.exportarGeralPng("L", [{ posicao: 1, equipa: "A", pontos: 5, desistente: true }], [{ numero: 1 }, { numero: 2 }], null);
igual("pública: jornadas sem estado contam como fechadas", ctx.__p.nota, "Depois de 2 jornadas");
igual("desistente da pública", ctx.__p.linhas[0].desistente, true);
await ctx.exportarJornadaPng("L", { numero: 3, estado: "ABERTA", treino: false, resultados: [
    { equipa: "Zeta", pontuacao: 10 }, { equipa: "Alfa", pontuacao: 30 }, { equipa: "Beta", pontuacao: 30 }] }, null);
igual("aberta: por pontos, nome desempata", ctx.__p.linhas.map(l => [l.posicao, l.equipa]), [[1, "Alfa"], [2, "Beta"], [3, "Zeta"]]);
igual("aberta: nota", ctx.__p.nota, "Jornada ainda aberta: resultados por confirmar");
await ctx.exportarJornadaPng("L", { numero: 4, estado: "FECHADA", treino: true, corrigidaEm: "x", resultados: [
    { equipa: "B", pontuacao: 1, posicao: 2 }, { equipa: "A", pontuacao: 1, posicao: 1 }] }, null);
igual("fechada: pela posição", ctx.__p.linhas.map(l => l.equipa), ["A", "B"]);
igual("fechada: título de treino", ctx.__p.titulo, "Jornada 4 (treino)");
igual("corrigida", ctx.__p.nota, "Resultados corrigidos pelo gestor");
console.log(falhas ? `${falhas} FALHAS` : "tudo ok");
process.exitCode = falhas ? 1 : 0;
