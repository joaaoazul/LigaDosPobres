package com.ligarecord.repository;

import com.ligarecord.domain.Boca;
import com.ligarecord.domain.ReacaoBoca;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class BocaRepositoryImpl extends RepositorioEmMemoria<Boca> implements BocaRepository {

    private final List<ReacaoBoca> reacoes = new ArrayList<>();

    @Override
    public Boca guardar(Boca boca) {
        return super.guardar(boca);
    }

    @Override
    public Optional<Boca> buscarPorId(UUID id) {
        return super.buscarPorId(id);
    }

    @Override
    public List<Boca> listarDaJornada(UUID jornadaId) {
        return entidades.stream()
                .filter(b -> b.getJornada().getId().equals(jornadaId))
                .sorted(Comparator.comparing(Boca::getCriadaEm))
                .toList();
    }

    @Override
    public long contarDoAutorDesde(UUID autorId, Instant desde) {
        return entidades.stream()
                .filter(b -> b.getAutor().getId().equals(autorId) && !b.getCriadaEm().isBefore(desde))
                .count();
    }

    @Override
    public void apagar(Boca boca) {
        reacoes.removeIf(r -> r.getBoca().getId().equals(boca.getId()));
        entidades.remove(boca);
    }

    @Override
    public ReacaoBoca guardarReacao(ReacaoBoca reacao) {
        reacoes.add(reacao);
        return reacao;
    }

    @Override
    public Optional<ReacaoBoca> buscarReacao(UUID bocaId, UUID autorId, String codigo) {
        return reacoes.stream()
                .filter(r -> r.getBoca().getId().equals(bocaId) && r.getAutor().getId().equals(autorId)
                        && r.getCodigo().equals(codigo))
                .findFirst();
    }

    @Override
    public List<ReacaoBoca> listarReacoes(Collection<UUID> bocaIds) {
        return reacoes.stream().filter(r -> bocaIds.contains(r.getBoca().getId())).toList();
    }

    @Override
    public void apagarReacao(ReacaoBoca reacao) {
        reacoes.remove(reacao);
    }
}
