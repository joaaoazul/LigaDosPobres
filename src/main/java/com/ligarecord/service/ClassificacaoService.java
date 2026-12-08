package com.ligarecord.service;

import com.ligarecord.domain.ClassificacaoGeral;
import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.Jornada;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.RegraDivida;
import com.ligarecord.domain.ResultadoJornada;
import com.ligarecord.domain.enums.EstadoEquipa;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@org.springframework.stereotype.Service
public class ClassificacaoService {

    /**
     * Soma os pontos das jornadas da liga e ordena as equipas por pontos
     * decrescentes. As equipas desistentes ficam sempre nas últimas posições.
     *
     * <p>Que jornadas contam depende da liga: por omissão contam todas, mas há
     * ligas em que o treino é um aquecimento e a tabela só começa a contar
     * quando as oficiais arrancam (ver {@link Liga#isPontosTreinoContam()}).
     */
    public List<ClassificacaoGeral> calcularClassificacao (Liga liga){
        return calcularClassificacao(liga, false);
    }

    /**
     * A mesma conta, só com jornadas fechadas. É a que se pode mostrar a quem
     * está de fora (o link público): uma jornada aberta tem pontuações a meio
     * de serem lançadas, ou erradas e por corrigir. O gestor e os treinadores
     * continuam a ver o total ao vivo, com a {@link #calcularClassificacao(Liga)}.
     */
    public List<ClassificacaoGeral> calcularClassificacaoFechada(Liga liga) {
        return calcularClassificacao(liga, true);
    }

    private List<ClassificacaoGeral> calcularClassificacao(Liga liga, boolean soFechadas){
        if (liga == null){
            throw new IllegalArgumentException("A liga é obrigatória.");
        }
        return calcularClassificacao(liga, jornada -> !soFechadas
                || jornada.getEstadoJ() == com.ligarecord.domain.enums.EstadoJornada.FECHADA);
    }

    /**
     * O que mudou com a última jornada fechada, equipa a equipa: os pontos
     * que lá fez e quantos lugares subiu (positivo) ou desceu (negativo). A
     * comparação é entre duas classificações só de jornadas fechadas, antes e
     * depois dessa jornada: a jornada aberta, com pontuações a meio, não
     * mexe na seta.
     *
     * <p>Sem jornada fechada que conte, o mapa vem vazio. Na primeira, a
     * variação vem a null (não havia lugar antes); nas equipas desistentes
     * também, que estão no fundo por outra razão.
     */
    public Map<UUID, Movimento> movimentoDaUltimaJornada(Liga liga) {
        if (liga == null) {
            throw new IllegalArgumentException("A liga é obrigatória.");
        }
        List<Jornada> fechadas = liga.getJornadas().stream()
                .filter(jornada -> contaParaATabela(liga, jornada))
                .filter(jornada -> jornada.getEstadoJ() == com.ligarecord.domain.enums.EstadoJornada.FECHADA)
                .sorted(Jornada.ORDEM_CRONOLOGICA)
                .toList();
        if (fechadas.isEmpty()) {
            return Map.of();
        }
        Jornada ultima = fechadas.get(fechadas.size() - 1);
        Set<Jornada> antes = new HashSet<>(fechadas.subList(0, fechadas.size() - 1));
        Set<Jornada> depois = new HashSet<>(fechadas);

        Map<UUID, Integer> lugarAntes = lugares(calcularClassificacao(liga, antes::contains));
        Map<UUID, Integer> lugarDepois = lugares(calcularClassificacao(liga, depois::contains));
        Map<UUID, Integer> pontosNaUltima = new HashMap<>();
        for (ResultadoJornada resultado : ultima.getResultadoJ()) {
            pontosNaUltima.merge(resultado.getEquipa().getId(), resultado.getPontuacao(), Integer::sum);
        }

        Map<UUID, Movimento> movimentos = new HashMap<>();
        for (Equipa equipa : liga.getEquipas()) {
            UUID id = equipa.getId();
            Integer variacao = antes.isEmpty() || equipa.getEstado() == EstadoEquipa.DESISTENTE
                    ? null
                    : lugarAntes.get(id) - lugarDepois.get(id);
            movimentos.put(id, new Movimento(pontosNaUltima.get(id), variacao));
        }
        return movimentos;
    }

    /**
     * A época de uma equipa, jornada fechada a jornada fechada, por ordem: os
     * pontos dela, a média da liga nessa jornada, o lugar que fez nela e o
     * lugar na geral depois dela. É o que a página de estatísticas desenha.
     *
     * <p>Entram também os treinos fechados, mesmo quando não contam para a
     * tabela: aí a geral fica como estava, mas os pontos e o lugar na jornada
     * dizem alguma coisa. Uma jornada aberta não entra (os pontos estão a
     * meio), nem uma em desempate.
     *
     * <p>{@code pontos} e {@code lugar} vêm a null quando a equipa não jogou
     * essa jornada (entrou depois, ou desistiu antes).
     */
    public List<JornadaDaEquipa> epocaDaEquipa(Liga liga, Equipa equipa) {
        if (liga == null || equipa == null) {
            throw new IllegalArgumentException("A liga e a equipa são obrigatórias.");
        }
        List<Jornada> fechadas = liga.getJornadas().stream()
                .filter(jornada -> jornada.getEstadoJ() == com.ligarecord.domain.enums.EstadoJornada.FECHADA)
                .sorted(Jornada.ORDEM_CRONOLOGICA)
                .toList();
        List<JornadaDaEquipa> epoca = new ArrayList<>();
        Set<Jornada> ate = new HashSet<>();
        for (Jornada jornada : fechadas) {
            ate.add(jornada);
            Integer geral = lugares(calcularClassificacao(liga, ate::contains)).get(equipa.getId());
            ResultadoJornada dela = jornada.getResultadoJ().stream()
                    .filter(resultado -> resultado.getEquipa().getId().equals(equipa.getId()))
                    .findFirst().orElse(null);
            double media = jornada.getResultadoJ().stream()
                    .mapToInt(ResultadoJornada::getPontuacao).average().orElse(0);
            epoca.add(new JornadaDaEquipa(
                    jornada.getId(),
                    jornada.getNumJornada(),
                    jornada.iseTreino(),
                    contaParaATabela(liga, jornada),
                    dela == null ? null : dela.getPontuacao(),
                    Math.round(media * 10) / 10.0,
                    dela == null || dela.getPosicao() <= 0 ? null : dela.getPosicao(),
                    jornada.getResultadoJ().size(),
                    geral));
        }
        return epoca;
    }

    /** Uma jornada fechada vista por uma equipa. Ver {@link #epocaDaEquipa}. */
    public record JornadaDaEquipa(UUID jornadaId, int numero, boolean treino, boolean contaParaATabela,
                                  Integer pontos, double mediaDaLiga, Integer lugar, int equipasNaJornada,
                                  Integer geral) {
    }

    /** Os pontos de uma equipa na última jornada fechada, e os lugares que ganhou com ela. */
    public record Movimento(Integer ultima, Integer variacao) {
    }

    private static Map<UUID, Integer> lugares(List<ClassificacaoGeral> classificacao) {
        Map<UUID, Integer> lugares = new HashMap<>();
        for (ClassificacaoGeral linha : classificacao) {
            lugares.put(linha.getEquipa().getId(), linha.getPosicao());
        }
        return lugares;
    }

    /**
     * A classificação só com as jornadas que o filtro deixa entrar (e que
     * contam para a tabela). Para quem precisa de a ver num momento da época,
     * como os avisos do jantar ({@link JantarService}).
     */
    List<ClassificacaoGeral> classificacaoCom(Liga liga, java.util.function.Predicate<Jornada> incluir) {
        return calcularClassificacao(liga, incluir);
    }

    static boolean contaParaATabela(Liga liga, Jornada jornada) {
        return !jornada.iseTreino() || liga.isPontosTreinoContam();
    }

    private List<ClassificacaoGeral> calcularClassificacao(Liga liga, java.util.function.Predicate<Jornada> incluir){
        Map<UUID, Integer> pontosPorEquipa = new HashMap<>();
        for (Equipa equipa : liga.getEquipas()){
            pontosPorEquipa.put(equipa.getId(), 0);
        }

        for (Jornada jornada : liga.getJornadas()){
            if (!contaParaATabela(liga, jornada)){
                continue;
            }
            if (!incluir.test(jornada)){
                continue;
            }
            for (ResultadoJornada resultado : jornada.getResultadoJ()){
                UUID equipaId = resultado.getEquipa().getId();
                pontosPorEquipa.merge(equipaId, resultado.getPontuacao(), Integer::sum);
            }
        }

        List<Equipa> ordenadas = new ArrayList<>(liga.getEquipas());
        ordenadas.sort(
                Comparator.comparing((Equipa equipa) -> equipa.getEstado() == EstadoEquipa.DESISTENTE)
                        .thenComparing(equipa -> pontosPorEquipa.getOrDefault(equipa.getId(), 0),
                                Comparator.reverseOrder())
                        // Só decide entre equipas com os mesmos pontos — ver
                        // Equipa.ordemDesempate. Sem desempate resolvido para
                        // este empate (ou para nenhum), fica tudo null e o
                        // nome continua a decidir, como sempre decidiu.
                        .thenComparing(equipa -> ordemDesempateValida(equipa, pontosPorEquipa),
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Equipa::getNome, String.CASE_INSENSITIVE_ORDER)
        );

        List<ClassificacaoGeral> classificacao = new ArrayList<>();
        for (int i = 0; i < ordenadas.size(); i++){
            Equipa equipa = ordenadas.get(i);
            classificacao.add(new ClassificacaoGeral(
                    UUID.randomUUID(),
                    equipa,
                    i + 1,
                    pontosPorEquipa.getOrDefault(equipa.getId(), 0)
            ));
        }

        return classificacao;
    }

    /**
     * O {@code ordemDesempate} da equipa, mas só se ainda for sobre o mesmo
     * empate em que foi fixado — {@code ordemDesempatePontos} guarda os
     * pontos desse empate. Sem isto, um desempate resolvido a 10 pontos
     * ficava a decidir também um empate posterior e completamente diferente,
     * a 15 pontos, entre outras equipas que nunca chegaram a ser comparadas.
     */
    private static Integer ordemDesempateValida(Equipa equipa, Map<UUID, Integer> pontosPorEquipa) {
        Integer pontosDoDesempate = equipa.getOrdemDesempatePontos();
        if (pontosDoDesempate == null) {
            return null;
        }
        Integer pontosAtuais = pontosPorEquipa.getOrDefault(equipa.getId(), 0);
        return pontosDoDesempate.equals(pontosAtuais) ? equipa.getOrdemDesempate() : null;
    }

    /**
     * Os grupos de equipas ativas empatadas em pontos na classificação geral
     * — hoje desempatadas por nome. Espelha
     * {@code JornadaService.resultadosEmpatados} e
     * {@code CobrancaPeriodoService.empatesPorDesfazer}: cada equipa entra,
     * no máximo, num grupo, porque se agrupa por pontuação. Desistentes ficam
     * de fora — já vão sempre para o fim, pontos à parte.
     */
    public List<List<Equipa>> gruposEmpatados(Liga liga) {
        Map<Integer, List<Equipa>> pontosPorEquipa = new LinkedHashMap<>();
        for (ClassificacaoGeral linha : calcularClassificacao(liga)) {
            if (linha.getEquipa().getEstado() != EstadoEquipa.ATIVA) {
                continue;
            }
            pontosPorEquipa.computeIfAbsent(linha.getPontosAcumulados(), pontos -> new ArrayList<>())
                    .add(linha.getEquipa());
        }
        return pontosPorEquipa.values().stream().filter(grupo -> grupo.size() > 1).toList();
    }

    /**
     * Fixa a ordem manual de desempate entre as equipas empatadas indicadas,
     * e devolve as equipas cujo {@code ordemDesempate} mudou — para quem
     * chama as gravar.
     *
     * <p>{@code ordem} tem de conter, uma só vez, exactamente as equipas de
     * todos os grupos empatados da liga — a mesma garantia usada no
     * desempate de uma jornada: a ordem só decide dentro do grupo de pontos a
     * que a equipa pertence, nunca troca equipas entre grupos diferentes.
     */
    public List<Equipa> aplicarDesempate(Liga liga, List<UUID> ordem) {
        if (ordem == null || ordem.isEmpty()) {
            throw new IllegalArgumentException("Indica a ordem das equipas empatadas.");
        }

        List<List<Equipa>> grupos = gruposEmpatados(liga);
        if (grupos.isEmpty()) {
            throw new IllegalStateException("Não há equipas empatadas para desempatar.");
        }

        Set<UUID> empatadas = grupos.stream().flatMap(List::stream)
                .map(Equipa::getId).collect(Collectors.toSet());
        Set<UUID> indicadas = new HashSet<>(ordem);
        if (indicadas.size() != ordem.size() || !indicadas.equals(empatadas)) {
            throw new IllegalArgumentException(
                    "A ordem tem de indicar, uma só vez, exactamente as equipas empatadas.");
        }

        Map<UUID, Integer> lugarNaOrdem = new HashMap<>();
        for (int i = 0; i < ordem.size(); i++) {
            lugarNaOrdem.put(ordem.get(i), i);
        }

        Map<UUID, Integer> pontosPorEquipa = new HashMap<>();
        for (ClassificacaoGeral linha : calcularClassificacao(liga)) {
            pontosPorEquipa.put(linha.getEquipa().getId(), linha.getPontosAcumulados());
        }

        List<Equipa> alteradas = new ArrayList<>();
        for (List<Equipa> grupo : grupos) {
            List<Equipa> ordenado = grupo.stream()
                    .sorted(Comparator.comparingInt(equipa -> lugarNaOrdem.get(equipa.getId())))
                    .toList();
            for (int i = 0; i < ordenado.size(); i++) {
                Equipa equipa = ordenado.get(i);
                equipa.setOrdemDesempate(i);
                equipa.setOrdemDesempatePontos(pontosPorEquipa.get(equipa.getId()));
                alteradas.add(equipa);
            }
        }
        return alteradas;
    }

    public List<Equipa> listarEquipas (Liga liga){
        return liga.getEquipas();
    }

    public List<Equipa> listarEquipasAtivas (Liga liga){
        return liga.getEquipas()
                .stream()
                .filter(equipa -> equipa.getEstado() == EstadoEquipa.ATIVA)
                .toList();
    }

    /**
     * O valor do período para quem está nesta posição, segundo a regra da liga
     * — da fórmula ou da tabela, conforme a escala que a regra usa.
     *
     * <p>A conta em si vive na {@link RegraDivida}, que é quem sabe qual das
     * duas está em vigor. Isto fica como porta de entrada porque é por aqui que
     * o resto da aplicação lhe chama.
     */
    public BigDecimal calcularValor(RegraDivida regra, int posicao) {
        return regra.valorDaPosicao(posicao);
    }

    /**
     * O mesmo, mas sabendo qual foi a última posição da jornada — é o que
     * permite ao {@link RegraDivida#getValorUltimoManual()} substituir o
     * valor de quem ficou em último. Ver {@link DividaService#processarFechoBloco}.
     */
    public BigDecimal calcularValor(RegraDivida regra, int posicao, int ultimaPosicao) {
        return regra.valorDaPosicao(posicao, ultimaPosicao);
    }


}
