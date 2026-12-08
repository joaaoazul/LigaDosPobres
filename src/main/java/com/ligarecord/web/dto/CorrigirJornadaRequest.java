package com.ligarecord.web.dto;

import java.util.List;
import java.util.UUID;

/**
 * As pontuações novas de uma jornada fechada, e a ordem das equipas que essas
 * pontuações deixarem empatadas (vazia se não ficar nenhuma). Basta mandar as
 * equipas cuja pontuação muda; as outras ficam como estão.
 */
public record CorrigirJornadaRequest(List<Pontuacao> pontuacoes, List<UUID> ordem) {

    /** {@code Integer} e não {@code int}: um campo em falta é um erro, não um zero. */
    public record Pontuacao(UUID equipaId, Integer pontuacao) {
    }
}
