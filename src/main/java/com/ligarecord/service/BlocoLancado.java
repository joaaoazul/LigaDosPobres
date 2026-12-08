package com.ligarecord.service;

import java.util.UUID;

/**
 * Saiu um bloco novo para a dívida de uma equipa: um período (automático ou à
 * mão), uma cobrança de época ou um acerto. É o que faz sair o aviso por email
 * ao treinador — ver {@link AvisosDeDivida}.
 *
 * <p>Leva só identificadores, e não as entidades: quem o ouve corre depois do
 * commit, noutra thread e noutra transação, onde as entidades desta já não
 * servem.
 */
public record BlocoLancado(UUID dividaId, UUID blocoId) {
}
