package com.ligarecord.service;

import java.util.UUID;

/**
 * Uma jornada ficou fechada, com as posições finais (pelo fecho ou depois de
 * desfeito um empate). É o que faz sair a notificação aos treinadores
 * ({@link NotificacoesPush}). Só o identificador, como {@link BlocoLancado}.
 */
public record JornadaFechada(UUID jornadaId) {
}
