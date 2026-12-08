package com.ligarecord.repository;

import com.ligarecord.domain.Boca;
import com.ligarecord.domain.ReacaoBoca;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** As bocas e as reações a elas: andam sempre juntas. */
public interface BocaRepository {

    Boca guardar(Boca boca);

    Optional<Boca> buscarPorId(UUID id);

    /** As bocas de uma jornada, da mais antiga para a mais recente. */
    List<Boca> listarDaJornada(UUID jornadaId);

    /** Quantas bocas esta conta escreveu desde aquele instante, em qualquer liga. */
    long contarDoAutorDesde(UUID autorId, Instant desde);

    /** Apaga a boca e as reações a ela. */
    void apagar(Boca boca);

    ReacaoBoca guardarReacao(ReacaoBoca reacao);

    Optional<ReacaoBoca> buscarReacao(UUID bocaId, UUID autorId, String codigo);

    List<ReacaoBoca> listarReacoes(Collection<UUID> bocaIds);

    void apagarReacao(ReacaoBoca reacao);
}
