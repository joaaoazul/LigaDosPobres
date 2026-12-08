package com.ligarecord.repository;

import com.ligarecord.domain.SubscricaoPush;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class SubscricaoPushRepositoryImpl extends RepositorioEmMemoria<SubscricaoPush>
        implements SubscricaoPushRepository {

    @Override
    public SubscricaoPush guardar(SubscricaoPush subscricao) {
        return super.guardar(subscricao);
    }

    @Override
    public Optional<SubscricaoPush> buscarPorEndpoint(String endpoint) {
        return entidades.stream().filter(s -> s.getEndpoint().equals(endpoint)).findFirst();
    }

    @Override
    public List<SubscricaoPush> listarDoGestor(UUID gestorId) {
        return entidades.stream()
                .filter(s -> s.getGestor().getId().equals(gestorId))
                .sorted(Comparator.comparing(SubscricaoPush::getCriadaEm))
                .toList();
    }

    @Override
    public void apagar(SubscricaoPush subscricao) {
        entidades.remove(subscricao);
    }

    @Override
    public void apagarPorEndpoint(String endpoint) {
        entidades.removeIf(s -> s.getEndpoint().equals(endpoint));
    }
}
