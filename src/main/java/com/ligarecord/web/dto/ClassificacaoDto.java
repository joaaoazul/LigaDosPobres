package com.ligarecord.web.dto;

import com.ligarecord.domain.ClassificacaoGeral;
import com.ligarecord.service.ClassificacaoService.Movimento;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Uma linha da classificação geral.
 *
 * <p>{@code ultima} e {@code variacao} contam a última jornada fechada que
 * conta para a tabela: os pontos que a equipa lá fez, e quantos lugares subiu
 * (positivo) ou desceu (negativo) com ela. A null quando não se sabe: sem
 * jornada fechada nenhuma, a equipa sem resultado nela, ou (a variação) na
 * primeira jornada e nas equipas desistentes.
 */
public record ClassificacaoDto(
        int posicao,
        UUID equipaId,
        String equipa,
        String treinador,
        String estado,
        int pontos,
        Integer ultima,
        Integer variacao) {

    public static List<ClassificacaoDto> de(List<ClassificacaoGeral> linhas, Map<UUID, Movimento> movimentos) {
        return linhas.stream().map(linha -> de(linha, movimentos.get(linha.getEquipa().getId()))).toList();
    }

    public static ClassificacaoDto de(ClassificacaoGeral linha, Movimento movimento) {
        return new ClassificacaoDto(
                linha.getPosicao(),
                linha.getEquipa().getId(),
                linha.getEquipa().getNome(),
                linha.getEquipa().getTreinador() == null ? null : linha.getEquipa().getTreinador().getNome(),
                linha.getEquipa().getEstado().name(),
                linha.getPontosAcumulados(),
                movimento == null ? null : movimento.ultima(),
                movimento == null ? null : movimento.variacao()
        );
    }
}
