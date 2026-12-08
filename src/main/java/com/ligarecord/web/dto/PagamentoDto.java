package com.ligarecord.web.dto;

import com.ligarecord.domain.Liga;
import com.ligarecord.service.DadosDePagamento;

/**
 * Como pagar a uma liga, já escrito para ler (IBAN em grupos de quatro, MB
 * Way em grupos de três). {@code null} quando o gestor não deixou nada.
 */
public record PagamentoDto(String iban, String mbway, String nota) {

    public static PagamentoDto de(Liga liga) {
        if (liga.getPagamentoIban() == null && liga.getPagamentoMbway() == null && liga.getPagamentoNota() == null) {
            return null;
        }
        return new PagamentoDto(DadosDePagamento.ibanLegivel(liga.getPagamentoIban()),
                DadosDePagamento.mbwayLegivel(liga.getPagamentoMbway()), liga.getPagamentoNota());
    }
}
