package com.ligarecord.service;

import com.ligarecord.domain.ClassificacaoGeral;
import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.Jornada;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.ResultadoJornada;
import com.ligarecord.domain.enums.EstadoEquipa;
import com.ligarecord.domain.enums.EstadoJornada;
import com.ligarecord.domain.enums.EstadoLiga;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * O jantar: quem está a caminho de o pagar e quanto falta a cada um para
 * fugir dele. Tudo calculado das jornadas fechadas, sem nada guardado.
 *
 * <p><b>A zona.</b> São os últimos 2 ou 3 lugares entre as equipas ativas
 * ({@link Liga#getZonaJantar()}), e só existe com equipas que cheguem para o
 * pódio e para ela sem se tocarem, como a barra da classificação
 * ({@code tamanhoZonaJantar} no classificacao.js).
 *
 * <p><b>A probabilidade.</b> Simula-se o resto da época muitas vezes: em cada
 * uma, cada equipa ativa faz nas jornadas que faltam um total tirado de uma
 * normal com a média dela e a variação típica da liga, e a própria média
 * também varia de simulação para simulação, mais quanto menos jornadas houver
 * (é uma estimativa, não uma certeza). Conta-se em quantas
 * acaba na zona. A média de cada equipa é puxada para a da liga enquanto há
 * poucas jornadas (três jornadas "imaginárias" na média da liga), para uma
 * primeira jornada boa ou má não valer por uma época inteira. A semente é
 * fixa por liga e por jornadas fechadas: o número não muda a cada visita,
 * só quando fecha uma jornada.
 *
 * <p>Sem saber quantas jornadas tem a época ({@link Liga#getJornadasOficiais()})
 * não há probabilidade nem contas: só a zona de agora.
 *
 * <p>Usa só jornadas fechadas, como o link público: uma jornada aberta tem
 * pontuações a meio, e uma probabilidade que salta enquanto o gestor escreve
 * não diz nada a ninguém.
 */
@Service
public class JantarService {

    /** Quantas épocas se simulam. Com 5000, um ponto percentual é estável. */
    static final int SIMULACOES = 5000;
    /** O peso da média da liga na média de cada equipa, em jornadas. */
    static final int JORNADAS_DE_PRIOR = 3;
    /** As primeiras jornadas de cada época são de treino (ver JornadaService). */
    static final int JORNADAS_DE_TREINO = 5;

    public record Previsao(int zona, Integer jornadasOficiais, Integer jornadasQueFaltam,
                           List<EquipaNoJantar> equipas) {
    }

    /**
     * Uma equipa ativa vista pelo jantar. {@code probabilidade} de 0 a 100,
     * com uma casa decimal, ou null sem jornadas que faltam conhecidas ou sem
     * jornadas fechadas. {@code contas}: a frase da salvação, ou null.
     */
    public record EquipaNoJantar(UUID equipaId, String equipa, int lugar, int pontos, boolean naZona,
                                 Double probabilidade, String contas) {
    }

    private final ClassificacaoService classificacaoService;

    public JantarService(ClassificacaoService classificacaoService) {
        this.classificacaoService = classificacaoService;
    }

    public Previsao previsao(Liga liga) {
        List<ClassificacaoGeral> ativas = classificacaoService.calcularClassificacaoFechada(liga).stream()
                .filter(linha -> linha.getEquipa().getEstado() == EstadoEquipa.ATIVA)
                .toList();
        int zona = tamanhoDaZona(liga, ativas.size());
        Integer faltam = jornadasQueFaltam(liga);
        if (zona == 0) {
            return new Previsao(0, liga.getJornadasOficiais(), faltam, List.of());
        }

        Map<UUID, Double> probabilidades = faltam == null ? Map.of() : probabilidades(liga, ativas, zona, faltam);
        int primeiroDaZona = ativas.size() - zona;
        List<EquipaNoJantar> equipas = new ArrayList<>();
        for (int i = 0; i < ativas.size(); i++) {
            ClassificacaoGeral linha = ativas.get(i);
            boolean naZona = i >= primeiroDaZona;
            equipas.add(new EquipaNoJantar(
                    linha.getEquipa().getId(),
                    linha.getEquipa().getNome(),
                    i + 1,
                    linha.getPontosAcumulados(),
                    naZona,
                    probabilidades.get(linha.getEquipa().getId()),
                    faltam == null ? null : contas(ativas, i, primeiroDaZona, faltam)));
        }
        return new Previsao(zona, liga.getJornadasOficiais(), faltam, equipas);
    }

    /**
     * Quem entrou na zona do jantar (+1) e quem saiu dela (-1) com esta
     * jornada, comparando a classificação de jornadas fechadas sem ela e com
     * ela. Vazio se a jornada não conta para a tabela ou não há zona.
     */
    public Map<UUID, Integer> mudancasDeZona(Liga liga, Jornada jornada) {
        if (!ClassificacaoService.contaParaATabela(liga, jornada)) {
            return Map.of();
        }
        java.util.function.Predicate<Jornada> antes = j -> j.getEstadoJ() == EstadoJornada.FECHADA
                && !j.getId().equals(jornada.getId());
        java.util.function.Predicate<Jornada> depois = j -> j.getEstadoJ() == EstadoJornada.FECHADA;
        Map<UUID, Boolean> zonaAntes = naZona(liga, classificacaoService.classificacaoCom(liga, antes));
        Map<UUID, Boolean> zonaDepois = naZona(liga, classificacaoService.classificacaoCom(liga, depois));
        if (zonaDepois.isEmpty()) {
            return Map.of();
        }
        // Antes da primeira jornada que conta estão todas a zero, ordenadas
        // por nome: "entrar na zona" aí seria uma questão de alfabeto.
        boolean haviaJogo = liga.getJornadas().stream()
                .anyMatch(j -> antes.test(j) && ClassificacaoService.contaParaATabela(liga, j));
        if (!haviaJogo) {
            return Map.of();
        }
        Map<UUID, Integer> mudancas = new HashMap<>();
        zonaDepois.forEach((equipaId, agora) -> {
            boolean dantes = zonaAntes.getOrDefault(equipaId, false);
            if (agora && !dantes) {
                mudancas.put(equipaId, 1);
            } else if (!agora && dantes) {
                mudancas.put(equipaId, -1);
            }
        });
        return mudancas;
    }

    // ------------------------------------------------------------ contas ---

    static int tamanhoDaZona(Liga liga, int equipasAtivas) {
        int zona = liga.getZonaJantar();
        return zona > 0 && equipasAtivas >= zona + 3 ? zona : 0;
    }

    /**
     * Quantas jornadas que contam para a tabela ainda não fecharam: as
     * oficiais que faltam para o total da época e, quando os treinos contam,
     * os treinos que faltam. Null sem o total da época; zero numa liga
     * terminada.
     */
    static Integer jornadasQueFaltam(Liga liga) {
        if (liga.getJornadasOficiais() == null) {
            return null;
        }
        if (liga.getEstado() != EstadoLiga.ATIVA) {
            return 0;
        }
        long oficiaisFechadas = liga.getJornadas().stream()
                .filter(j -> !j.iseTreino() && j.getEstadoJ() == EstadoJornada.FECHADA).count();
        long treinosFechados = liga.getJornadas().stream()
                .filter(j -> j.iseTreino() && j.getEstadoJ() == EstadoJornada.FECHADA).count();
        long faltam = Math.max(0, liga.getJornadasOficiais() - oficiaisFechadas);
        if (liga.isPontosTreinoContam()) {
            faltam += Math.max(0, JORNADAS_DE_TREINO - treinosFechados);
        }
        return (int) faltam;
    }

    private static Map<UUID, Boolean> naZona(Liga liga, List<ClassificacaoGeral> classificacao) {
        List<ClassificacaoGeral> ativas = classificacao.stream()
                .filter(linha -> linha.getEquipa().getEstado() == EstadoEquipa.ATIVA)
                .toList();
        int zona = tamanhoDaZona(liga, ativas.size());
        if (zona == 0) {
            return Map.of();
        }
        Map<UUID, Boolean> mapa = new HashMap<>();
        for (int i = 0; i < ativas.size(); i++) {
            mapa.put(ativas.get(i).getEquipa().getId(), i >= ativas.size() - zona);
        }
        return mapa;
    }

    /**
     * A frase da salvação. Na zona: quanto tem de recuperar à primeira equipa
     * de fora. Fora dela: a folga para a primeira equipa de dentro. Com a
     * época acabada, o veredicto. Um empate em pontos no fim decide-se pelo
     * desempate do gestor, por isso "sair" quer dizer ficar à frente.
     */
    static String contas(List<ClassificacaoGeral> ativas, int indice, int primeiroDaZona, int faltam) {
        boolean naZona = indice >= primeiroDaZona;
        int pontos = ativas.get(indice).getPontosAcumulados();
        if (faltam == 0) {
            return naZona ? "Época acabada: paga o jantar." : "Época acabada: escapou ao jantar.";
        }
        String emFaltam = faltam == 1 ? "na última jornada" : "nas " + faltam + " jornadas que faltam";
        if (naZona) {
            ClassificacaoGeral salvo = ativas.get(primeiroDaZona - 1);
            int recuperar = salvo.getPontosAcumulados() - pontos + 1;
            if (recuperar <= 1) {
                return "Empatado com " + salvo.getEquipa().getNome()
                        + ", o último fora da zona: basta fazer mais pontos do que ele " + emFaltam + ".";
            }
            int porJornada = (recuperar + faltam - 1) / faltam;
            return "Para sair da zona tem de recuperar " + recuperar + " pontos a " + salvo.getEquipa().getNome()
                    + " " + emFaltam + (faltam > 1 ? " (" + porJornada + " por jornada)." : ".");
        }
        ClassificacaoGeral perigo = ativas.get(primeiroDaZona);
        int folga = pontos - perigo.getPontosAcumulados();
        if (folga == 0) {
            return "Empatado com " + perigo.getEquipa().getNome()
                    + ", o primeiro da zona do jantar: está por um fio.";
        }
        return folga + (folga == 1 ? " ponto" : " pontos") + " de folga para a zona do jantar ("
                + perigo.getEquipa().getNome() + "), com " + (faltam == 1 ? "1 jornada" : faltam + " jornadas")
                + " por jogar.";
    }

    /** A simulação. Ver o comentário da classe. */
    private Map<UUID, Double> probabilidades(Liga liga, List<ClassificacaoGeral> ativas, int zona, int faltam) {
        // Os pontos de cada equipa ativa em cada jornada fechada que conta.
        Map<UUID, List<Integer>> pontosPorEquipa = new HashMap<>();
        ativas.forEach(linha -> pontosPorEquipa.put(linha.getEquipa().getId(), new ArrayList<>()));
        int jornadasFechadas = 0;
        for (Jornada jornada : liga.getJornadas()) {
            if (jornada.getEstadoJ() != EstadoJornada.FECHADA || !ClassificacaoService.contaParaATabela(liga, jornada)) {
                continue;
            }
            jornadasFechadas++;
            for (ResultadoJornada resultado : jornada.getResultadoJ()) {
                List<Integer> dela = pontosPorEquipa.get(resultado.getEquipa().getId());
                if (dela != null) {
                    dela.add(resultado.getPontuacao());
                }
            }
        }
        if (jornadasFechadas == 0) {
            return Map.of();
        }

        Map<UUID, Double> resultado = new HashMap<>();
        if (faltam == 0) {
            int primeiroDaZona = ativas.size() - zona;
            for (int i = 0; i < ativas.size(); i++) {
                resultado.put(ativas.get(i).getEquipa().getId(), i >= primeiroDaZona ? 100.0 : 0.0);
            }
            return resultado;
        }

        double soma = 0;
        int n = 0;
        for (List<Integer> dela : pontosPorEquipa.values()) {
            for (int p : dela) {
                soma += p;
                n++;
            }
        }
        double mediaDaLiga = n == 0 ? 0 : soma / n;

        int equipas = ativas.size();
        double[] media = new double[equipas];
        double[] jogadas = new double[equipas];
        double residuos = 0;
        int graus = 0;
        for (int i = 0; i < equipas; i++) {
            List<Integer> dela = pontosPorEquipa.get(ativas.get(i).getEquipa().getId());
            double somaDela = dela.stream().mapToInt(Integer::intValue).sum();
            media[i] = (somaDela + JORNADAS_DE_PRIOR * mediaDaLiga) / (dela.size() + JORNADAS_DE_PRIOR);
            jogadas[i] = dela.size() + JORNADAS_DE_PRIOR;
            if (dela.size() > 1) {
                double mediaPropria = somaDela / dela.size();
                for (int p : dela) {
                    residuos += (p - mediaPropria) * (p - mediaPropria);
                }
                graus += dela.size() - 1;
            }
        }
        double desvio;
        if (graus > 0) {
            desvio = Math.sqrt(residuos / graus);
        } else {
            // Só uma jornada: a dispersão entre equipas é o melhor que há.
            double var = 0;
            for (List<Integer> dela : pontosPorEquipa.values()) {
                for (int p : dela) {
                    var += (p - mediaDaLiga) * (p - mediaDaLiga);
                }
            }
            desvio = n > 1 ? Math.sqrt(var / (n - 1)) : 1;
        }
        desvio = Math.max(desvio, 1);

        Random aleatorio = new Random(liga.getId().getMostSignificantBits() ^ (31L * jornadasFechadas));
        double desvioDoResto = desvio * Math.sqrt(faltam);
        int[] vezesNaZona = new int[equipas];
        double[] total = new double[equipas];
        Integer[] ordem = new Integer[equipas];
        for (int s = 0; s < SIMULACOES; s++) {
            for (int i = 0; i < equipas; i++) {
                // A média de cada equipa é uma estimativa: com poucas jornadas
                // pode estar bem ao lado. Tirá-la também à sorte, em cada
                // época simulada, evita certezas que os dados não dão.
                double mediaDestaEpoca = media[i] + desvio / Math.sqrt(jogadas[i]) * aleatorio.nextGaussian();
                double resto = Math.max(0, faltam * mediaDestaEpoca + desvioDoResto * aleatorio.nextGaussian());
                // O desempate do fim é do gestor: aqui um empate é uma moeda ao ar.
                total[i] = ativas.get(i).getPontosAcumulados() + Math.round(resto) + aleatorio.nextDouble() * 0.5;
                ordem[i] = i;
            }
            java.util.Arrays.sort(ordem, (a, b) -> Double.compare(total[b], total[a]));
            for (int lugar = equipas - zona; lugar < equipas; lugar++) {
                vezesNaZona[ordem[lugar]]++;
            }
        }
        for (int i = 0; i < equipas; i++) {
            double percentagem = 100.0 * vezesNaZona[i] / SIMULACOES;
            resultado.put(ativas.get(i).getEquipa().getId(), Math.round(percentagem * 10) / 10.0);
        }
        return resultado;
    }

    /** Para os testes: uma equipa da liga pelo id. */
    static Equipa equipa(Liga liga, UUID id) {
        return liga.getEquipas().stream().filter(e -> e.getId().equals(id)).findFirst().orElseThrow();
    }
}
