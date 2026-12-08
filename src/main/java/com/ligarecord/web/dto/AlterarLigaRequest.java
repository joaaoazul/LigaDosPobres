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
 */
public record AlterarLigaRequest(Boolean pontosTreinoContam, Boolean avisosEmail, Integer zonaJantar) {
}
