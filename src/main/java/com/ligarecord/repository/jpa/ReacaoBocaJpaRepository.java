package com.ligarecord.repository.jpa;

import com.ligarecord.domain.ReacaoBoca;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReacaoBocaJpaRepository extends JpaRepository<ReacaoBoca, UUID> {

    Optional<ReacaoBoca> findByBocaIdAndAutorIdAndCodigo(UUID bocaId, UUID autorId, String codigo);

    List<ReacaoBoca> findByBocaIdIn(Collection<UUID> bocaIds);

    @Modifying
    @Query("delete from ReacaoBoca r where r.boca.id = :bocaId")
    void apagarDaBoca(@Param("bocaId") UUID bocaId);
}
