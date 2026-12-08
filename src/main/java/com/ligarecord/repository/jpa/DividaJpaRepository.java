package com.ligarecord.repository.jpa;

import com.ligarecord.domain.Divida;
import com.ligarecord.domain.enums.EstadoDivida;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DividaJpaRepository extends JpaRepository<Divida, UUID> {

    @EntityGraph(attributePaths = {"blocos"})
    Optional<Divida> findByEquipaId(UUID equipaId);

    @EntityGraph(attributePaths = {"blocos", "equipa"})
    List<Divida> findByEquipaLigaIdAndEstado(UUID ligaId, EstadoDivida estado);

    /** Os blocos vêm no mesmo pedido: é sobre eles que o pote da liga é somado. */
    @EntityGraph(attributePaths = {"blocos"})
    List<Divida> findByEquipaLigaId(UUID ligaId);

    /** Ver {@link com.ligarecord.repository.DividaRepository#avisarPagamento}. */
    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true, clearAutomatically = true)
    @org.springframework.data.jpa.repository.Query("update BlocoDivida b set b.pagamentoAvisadoEm = :agora "
            + "where b.divida.id = :dividaId and b.estado = com.ligarecord.domain.enums.EstadoDivida.PENDENTE "
            + "and b.valor > 0 and b.pagamentoAvisadoEm is null")
    int marcarPagamentoAvisado(@org.springframework.data.repository.query.Param("dividaId") UUID dividaId,
                               @org.springframework.data.repository.query.Param("agora") java.time.Instant agora);

    @org.springframework.data.jpa.repository.Query("select b.id from BlocoDivida b "
            + "where b.divida.id = :dividaId and b.pagamentoAvisadoEm = :agora")
    List<UUID> blocosAvisadosEm(@org.springframework.data.repository.query.Param("dividaId") UUID dividaId,
                                @org.springframework.data.repository.query.Param("agora") java.time.Instant agora);

    @EntityGraph(attributePaths = {"blocos", "equipa", "equipa.liga"})
    List<Divida> findByEquipaTreinadorContaIdOrderByEquipaLigaNomeAscEquipaNomeAsc(UUID contaId);
}
