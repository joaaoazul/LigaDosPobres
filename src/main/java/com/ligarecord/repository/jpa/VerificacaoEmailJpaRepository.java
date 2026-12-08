package com.ligarecord.repository.jpa;

import com.ligarecord.domain.VerificacaoEmail;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface VerificacaoEmailJpaRepository extends JpaRepository<VerificacaoEmail, UUID> {

    /** A conta vem junto: confirmar precisa dela logo a seguir. */
    @EntityGraph(attributePaths = {"gestor"})
    Optional<VerificacaoEmail> findByCodigoHash(String codigoHash);

    long countByGestorIdAndEnviadaTrueAndCriadoEmAfter(UUID gestorId, Instant desde);
}
