package com.ligarecord.web.dto;

/**
 * O que se pode mudar numa liga já criada. Campos a null ficam como estão — um
 * cliente que só quer mexer numa coisa não tem de reenviar as outras.
 *
 * <p>{@code avisosEmail}: se os treinadores recebem um email quando sai um
 * bloco de dívida para a equipa deles.
 *
 * <p>{@code zonaJantar}: quantas equipas ficam por baixo da barra "Estes pagam
 * o jantar todo" (0, 2 ou 3).
 *
 * <p>{@code jornadasOficiais}: quantas jornadas oficiais tem a época (1 a
 * 100), ou 0 para deixar de dizer.
 */
public record AlterarLigaRequest(Boolean pontosTreinoContam, Boolean avisosEmail, Integer zonaJantar,
                                 Integer jornadasOficiais) {
}
