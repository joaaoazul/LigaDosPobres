package com.ligarecord.repository.jpa;

import com.ligarecord.domain.SubscricaoPush;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SubscricaoPushJpaRepository extends JpaRepository<SubscricaoPush, UUID> {

    Optional<SubscricaoPush> findByEndpoint(String endpoint);

    List<SubscricaoPush> findByGestorIdOrderByCriadaEmAsc(UUID gestorId);

    @Modifying
    @Query("delete from SubscricaoPush s where s.endpoint = :endpoint")
    void apagarPorEndpoint(@Param("endpoint") String endpoint);
}
