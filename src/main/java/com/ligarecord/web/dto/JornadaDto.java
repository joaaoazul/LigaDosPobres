package com.ligarecord.web.dto;

import com.ligarecord.domain.Jornada;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record JornadaDto(
        UUID id,
        int numero,
        String estado,
        String tipo,
        boolean treino,
        List<ResultadoDto> resultados,
        Instant corrigidaEm,
        List<CorrecaoJornadaDto> correcoes) {

    /**
     * A vista de quem não é o gestor da liga (o treinador): sem os acertos em
     * euros das correções. É a vista por omissão de propósito: mostrar valores
     * tem de ser pedido, com {@link #paraGestor}, e não esquecido.
     */
    public static JornadaDto de(Jornada jornada) {
        return de(jornada, false);
    }

    /** A vista do gestor da liga, com tudo o que as correções lançaram. */
    public static JornadaDto paraGestor(Jornada jornada) {
        return de(jornada, true);
    }

    private static JornadaDto de(Jornada jornada, boolean paraGestor) {
        return new JornadaDto(
                jornada.getId(),
                jornada.getNumJornada(),
                jornada.getEstadoJ().name(),
                jornada.getTipoJornada() == null ? null : jornada.getTipoJornada().name(),
                jornada.iseTreino(),
                jornada.getResultadoJ().stream().map(ResultadoDto::de).toList(),
                jornada.getCorrigidaEm(),
                jornada.getCorrecoes().stream()
                        .map(paraGestor ? CorrecaoJornadaDto::paraGestor : CorrecaoJornadaDto::publica)
                        .toList()
        );
    }
}
