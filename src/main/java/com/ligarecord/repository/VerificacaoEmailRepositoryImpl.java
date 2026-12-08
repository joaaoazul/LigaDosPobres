package com.ligarecord.repository;

import com.ligarecord.domain.VerificacaoEmail;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public class VerificacaoEmailRepositoryImpl extends RepositorioEmMemoria<VerificacaoEmail>
        implements VerificacaoEmailRepository {

    @Override
    public VerificacaoEmail guardar(VerificacaoEmail verificacao) {
        return super.guardar(verificacao);
    }

    @Override
    public Optional<VerificacaoEmail> buscarPorCodigoHash(String codigoHash) {
        return entidades.stream()
                .filter(v -> v.getCodigoHash().equals(codigoHash))
                .findFirst();
    }

    @Override
    public long contarEnviadasDoGestorDesde(UUID gestorId, Instant desde) {
        return entidades.stream()
                .filter(VerificacaoEmail::isEnviada)
                .filter(v -> v.getGestor().getId().equals(gestorId))
                .filter(v -> v.getCriadoEm().isAfter(desde))
                .count();
    }
}
