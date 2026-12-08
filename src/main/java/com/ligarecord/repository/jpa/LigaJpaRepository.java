package com.ligarecord.repository.jpa;

import com.ligarecord.domain.Liga;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LigaJpaRepository extends JpaRepository<Liga, UUID> {

    @EntityGraph(attributePaths = {"equipas", "equipas.treinador"})
    List<Liga> findByGestorIdOrderByNome(UUID gestorId);

    /*
     * Sem @EntityGraph: o Hibernate não consegue carregar "equipas" e "jornadas"
     * na mesma consulta (MultipleBagFetchException). As coleções são carregadas
     * dentro da transação de leitura do controller.
     */
    Optional<Liga> findByIdAndGestorId(UUID id, UUID gestorId);

    Optional<Liga> findByCodigoPublico(String codigoPublico);

    /** Ver {@link com.ligarecord.repository.LigaRepository#reservarLembrete}. */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("update Liga l set l.ultimoLembreteEm = :agora "
            + "where l.id = :id and (l.ultimoLembreteEm is null or l.ultimoLembreteEm < :limite)")
    int reservarLembrete(@org.springframework.data.repository.query.Param("id") UUID id,
                         @org.springframework.data.repository.query.Param("agora") java.time.Instant agora,
                         @org.springframework.data.repository.query.Param("limite") java.time.Instant limite);
}
