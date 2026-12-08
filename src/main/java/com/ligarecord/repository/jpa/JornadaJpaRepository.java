package com.ligarecord.repository.jpa;

import com.ligarecord.domain.Jornada;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.Optional;
import java.util.UUID;

public interface JornadaJpaRepository extends JpaRepository<Jornada, UUID> {

    @EntityGraph(attributePaths = {"resultadoJ", "resultadoJ.equipa"})
    Optional<Jornada> findByIdAndLigaGestorId(UUID id, UUID gestorId);

    /** Ver {@link com.ligarecord.repository.JornadaRepository#trancarPorIdEGestor}. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select j from Jornada j where j.id = :id and j.liga.gestor.id = :gestorId")
    Optional<Jornada> trancarPorIdEGestor(@Param("id") UUID id, @Param("gestorId") UUID gestorId);
}
