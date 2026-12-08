package com.ligarecord.web.dto;

import com.ligarecord.domain.CorrecaoJornada;

import java.time.Instant;

/**
 * Uma linha do histórico de correções de uma jornada.
 *
 * <p>{@code detalheGestor} (os acertos em euros e os avisos) só vem na vista do
 * gestor; na do treinador vem sempre nulo — ver {@link JornadaDto}.
 */
public record CorrecaoJornadaDto(Instant feitaEm, String descricao, String detalheGestor) {

    public static CorrecaoJornadaDto paraGestor(CorrecaoJornada correcao) {
        return new CorrecaoJornadaDto(correcao.getFeitaEm(), correcao.getDescricao(), correcao.getDetalheGestor());
    }

    public static CorrecaoJornadaDto publica(CorrecaoJornada correcao) {
        return new CorrecaoJornadaDto(correcao.getFeitaEm(), correcao.getDescricao(), null);
    }
}
