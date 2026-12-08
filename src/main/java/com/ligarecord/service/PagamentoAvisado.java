package com.ligarecord.service;

import java.util.List;
import java.util.UUID;

/**
 * Um treinador carregou em "Já paguei" e havia blocos novos a marcar. É o que
 * faz sair o email ao gestor ({@link AvisosDeDivida}). Só identificadores,
 * pela mesma razão que {@link BlocoLancado}.
 */
public record PagamentoAvisado(UUID dividaId, List<UUID> blocoIds) {
}
