package com.ligarecord.web.dto;

import com.ligarecord.service.CorrecaoDeJornada;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * A resposta a uma correção: a jornada como ficou, o dinheiro acertado por
 * equipa, e os avisos sobre o que a correção não recalculou.
 */
public record ResultadoCorrecaoDto(JornadaDto jornada, List<AcertoDto> acertos, List<String> avisos) {

    public record AcertoDto(UUID equipaId, String equipa, BigDecimal valor) {
    }

    public static ResultadoCorrecaoDto de(CorrecaoDeJornada correcao) {
        return new ResultadoCorrecaoDto(
                JornadaDto.paraGestor(correcao.jornada()),
                correcao.acertos().stream()
                        .map(acerto -> new AcertoDto(acerto.equipa().getId(), acerto.equipa().getNome(),
                                acerto.valor()))
                        .toList(),
                correcao.avisos());
    }
}
