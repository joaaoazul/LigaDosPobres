package com.ligarecord.repository;

import com.ligarecord.domain.VerificacaoEmail;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface VerificacaoEmailRepository {

    VerificacaoEmail guardar(VerificacaoEmail verificacao);

    /** Sem filtro por dono: o link pode ser aberto noutro aparelho, sem sessão. */
    Optional<VerificacaoEmail> buscarPorCodigoHash(String codigoHash);

    /**
     * Quantos links saíram para esta conta desde um dado momento, para travar
     * quem carregue em "reenviar" dezenas de vezes. Os que falharam não contam.
     */
    long contarEnviadasDoGestorDesde(UUID gestorId, Instant desde);
}
