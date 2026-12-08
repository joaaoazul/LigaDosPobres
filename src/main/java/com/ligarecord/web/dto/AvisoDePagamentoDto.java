package com.ligarecord.web.dto;

import com.ligarecord.service.DividaService.AvisoDePagamento;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Uma equipa cujo treinador carregou em "Já paguei" e que o gestor ainda não
 * confirmou nem recusou: o que está avisado, e desde quando. Só vai na vista
 * do gestor.
 */
public record AvisoDePagamentoDto(UUID equipaId, String equipa, BigDecimal valor, Instant desde) {

    public static AvisoDePagamentoDto de(AvisoDePagamento aviso) {
        return new AvisoDePagamentoDto(aviso.equipa().getId(), aviso.equipa().getNome(), aviso.valor(), aviso.desde());
    }
}
