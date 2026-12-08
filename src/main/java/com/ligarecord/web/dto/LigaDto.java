package com.ligarecord.web.dto;

import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.enums.EstadoEquipa;

import java.util.UUID;

public record LigaDto(
        UUID id,
        String nome,
        String estado,
        int maxEquipas,
        int totalEquipas,
        int equipasAtivas,
        int totalJornadas,
        boolean temLogo,
        boolean pontosTreinoContam,
        boolean avisosEmail,
        int zonaJantar,
        java.time.Instant ultimoLembreteEm,
        PagamentoDto pagamento,
        UUID ligaAnteriorId,
        UUID ligaSeguinteId,
        java.time.Instant criadaEm,
        java.time.Instant terminadaEm,
        Integer jornadasOficiais) {

    public static LigaDto de(Liga liga) {
        int ativas = 0;
        for (Equipa equipa : liga.getEquipas()) {
            if (equipa.getEstado() == EstadoEquipa.ATIVA) {
                ativas++;
            }
        }
        return new LigaDto(
                liga.getId(),
                liga.getNome(),
                liga.getEstado().name(),
                liga.getMaxEquipas(),
                liga.getEquipas().size(),
                ativas,
                liga.getJornadas().size(),
                liga.temLogo(),
                liga.isPontosTreinoContam(),
                liga.isAvisosEmail(),
                liga.getZonaJantar(),
                liga.getUltimoLembreteEm(),
                PagamentoDto.de(liga),
                liga.getLigaAnteriorId(),
                liga.getLigaSeguinteId(),
                liga.getCriadaEm(),
                liga.getTerminadaEm(),
                liga.getJornadasOficiais()
        );
    }
}
