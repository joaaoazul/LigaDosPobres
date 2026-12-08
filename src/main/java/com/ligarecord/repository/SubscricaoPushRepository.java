package com.ligarecord.repository;

import com.ligarecord.domain.SubscricaoPush;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SubscricaoPushRepository {

    SubscricaoPush guardar(SubscricaoPush subscricao);

    Optional<SubscricaoPush> buscarPorEndpoint(String endpoint);

    /** Os aparelhos de uma conta, do mais antigo para o mais recente. */
    List<SubscricaoPush> listarDoGestor(UUID gestorId);

    void apagar(SubscricaoPush subscricao);

    /** Apaga pelo endpoint, sem ler antes: é o que se faz quando o serviço diz que já não existe. */
    void apagarPorEndpoint(String endpoint);
}
