package com.ligarecord.web.dto;

import com.ligarecord.domain.ClassificacaoGeral;
import com.ligarecord.domain.Jornada;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.ResultadoJornada;
import com.ligarecord.domain.enums.EstadoEquipa;
import com.ligarecord.domain.enums.EstadoJornada;

import java.util.Comparator;
import java.util.List;

/**
 * O que o link público mostra, e só isto: nomes das equipas, pontos e
 * posições. Sem ids (não há nada que se possa pedir com eles), sem nomes de
 * treinadores (são pessoas, e o link anda por grupos de WhatsApp), sem
 * dinheiro nenhum, nem o pote.
 *
 * <p>Só jornadas fechadas: uma aberta tem pontuações a meio de serem
 * lançadas, e mostrá-las era publicar uma classificação que ainda não existe.
 */
public record LigaPublicaDto(
        String nome,
        boolean terminada,
        boolean temLogo,
        List<Linha> classificacao,
        List<JornadaPublica> jornadas) {

    public record Linha(int posicao, String equipa, int pontos, boolean desistente) {
    }

    public record JornadaPublica(int numero, boolean treino, boolean corrigida, List<Resultado> resultados) {
    }

    public record Resultado(int posicao, String equipa, int pontuacao) {
    }

    public static LigaPublicaDto de(Liga liga, List<ClassificacaoGeral> classificacao) {
        return new LigaPublicaDto(
                liga.getNome(),
                liga.getEstado() != com.ligarecord.domain.enums.EstadoLiga.ATIVA,
                liga.temLogo(),
                classificacao.stream()
                        .map(linha -> new Linha(linha.getPosicao(), linha.getEquipa().getNome(),
                                linha.getPontosAcumulados(),
                                linha.getEquipa().getEstado() != EstadoEquipa.ATIVA))
                        .toList(),
                liga.getJornadas().stream()
                        .filter(jornada -> jornada.getEstadoJ() == EstadoJornada.FECHADA)
                        .sorted(Jornada.ORDEM_CRONOLOGICA.reversed())
                        .map(LigaPublicaDto::jornada)
                        .toList());
    }

    private static JornadaPublica jornada(Jornada jornada) {
        return new JornadaPublica(
                jornada.getNumJornada(),
                jornada.iseTreino(),
                jornada.getCorrigidaEm() != null,
                jornada.getResultadoJ().stream()
                        .sorted(Comparator.comparingInt(ResultadoJornada::getPosicao)
                                .thenComparing(r -> r.getEquipa().getNome()))
                        .map(r -> new Resultado(r.getPosicao(), r.getEquipa().getNome(), r.getPontuacao()))
                        .toList());
    }
}
