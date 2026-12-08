package com.ligarecord.repository.jpa;

import com.ligarecord.domain.Boca;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface BocaJpaRepository extends JpaRepository<Boca, UUID> {

    List<Boca> findByJornadaIdOrderByCriadaEmAsc(UUID jornadaId);

    long countByAutorIdAndCriadaEmGreaterThanEqual(UUID autorId, Instant desde);
}
