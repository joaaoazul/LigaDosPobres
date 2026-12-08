package com.ligarecord.service;

import java.util.List;
import java.util.UUID;

/**
 * O gestor marcou blocos como pagos. É o que faz sair a notificação ao
 * treinador ({@link NotificacoesPush}). Só identificadores, como
 * {@link BlocoLancado}.
 */
public record PagamentoConfirmado(UUID dividaId, List<UUID> blocoIds) {
}
