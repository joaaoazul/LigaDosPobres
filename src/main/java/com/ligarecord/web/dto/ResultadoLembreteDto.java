package com.ligarecord.web.dto;

import com.ligarecord.service.AvisosDeDivida;

import java.util.List;

/**
 * A resposta a "Lembrar quem deve": quantos avisos seguiram, e as equipas que
 * devem mas cujo treinador não recebe avisos (sem conta, ou com os avisos
 * desligados) — a essas o gestor tem de lembrar à mão.
 */
public record ResultadoLembreteDto(int aCaminho, List<String> semAviso, int semDivida) {

    public static ResultadoLembreteDto de(AvisosDeDivida.ResultadoLembrete resultado) {
        return new ResultadoLembreteDto(resultado.aCaminho(), resultado.semAviso(), resultado.semDivida());
    }
}
