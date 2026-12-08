package com.ligarecord.repository;

import com.ligarecord.domain.Jornada;

import java.util.Optional;
import java.util.UUID;

public interface JornadaRepository {

    Jornada guardar(Jornada jornada);

    /**
     * Sem filtro por dono: só para o que corre fora de um pedido, depois do
     * commit (as notificações de jornada fechada). Nunca a partir de um
     * controlador.
     */
    Optional<Jornada> buscarPorId(UUID id);

    /** Filtrada pelo gestor dono da liga a que a jornada pertence. */
    Optional<Jornada> buscarPorIdEGestor(UUID id, UUID gestorId);

    /**
     * A mesma busca, mas com a linha da jornada trancada até ao fim da
     * transação (SELECT ... FOR UPDATE). Para fechar: dois fechos em paralelo
     * ficam em fila, e o segundo lê a jornada já fechada e leva um 409.
     *
     * <p>O {@code @Version} da jornada sozinho não chegava: só trava a corrida
     * quando a jornada é gravada, e antes disso os dois fechos já tinham escrito
     * as posições dos resultados e as dívidas, por ordens diferentes. Dava
     * impasses na base (deadlock) e um 500 em vez do 409.
     */
    Optional<Jornada> trancarPorIdEGestor(UUID id, UUID gestorId);
}
