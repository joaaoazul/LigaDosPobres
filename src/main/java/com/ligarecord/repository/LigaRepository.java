package com.ligarecord.repository;

import com.ligarecord.domain.Gestor;
import com.ligarecord.domain.Liga;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LigaRepository {

    Liga guardarLiga(Liga liga);

    /** Apenas as ligas deste gestor. */
    List<Liga> listarLigas(Gestor gestor);

    /**
     * Procura filtrada pelo dono. Quem se esquecer de verificar a autorização
     * obtém um resultado vazio, não os dados de outro gestor.
     */
    Optional<Liga> buscarPorIdEGestor(UUID id, UUID gestorId);

    /**
     * Sem filtro de dono: só para quem verifica a seguir se a conta está na
     * liga por outra via (as bocas, onde também entram os treinadores).
     */
    Optional<Liga> buscarPorId(UUID id);

    /**
     * Marca o lembrete de dívidas desta liga como feito agora, só se o último
     * tiver sido antes de {@code limite}. Devolve se marcou.
     *
     * <p>Verificar e marcar numa operação só, na base de dados: a liga não tem
     * versão, e ler a data, compará-la e gravá-la depois deixava dois pedidos
     * simultâneos passar o travão os dois.
     */
    /** A liga do link público com este código, se estiver ligado. */
    Optional<Liga> buscarPorCodigoPublico(String codigo);

    /**
     * Manda já para a base o que está pendente. Para quando a ordem das
     * escritas importa: passar o código do link público de uma época para a
     * seguinte esbarrava na unicidade, porque o Hibernate faz as inserções
     * antes das atualizações.
     */
    default void gravarJa() {
    }

    boolean reservarLembrete(Liga liga, java.time.Instant agora, java.time.Instant limite);
}
