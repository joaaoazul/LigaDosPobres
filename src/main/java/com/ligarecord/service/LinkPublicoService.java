package com.ligarecord.service;

import com.ligarecord.domain.Liga;
import com.ligarecord.repository.LigaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * O link público da classificação de uma liga.
 *
 * <p>Quem tem o link vê a classificação geral e as jornadas, sem conta. Nada
 * de dinheiro, nada de treinadores, nada de emails: é para pôr no grupo de
 * WhatsApp da liga, e o que lá se põe sai do controlo de quem o pôs. A
 * proteção é o código, aleatório e grande, como no convite de treinador.
 *
 * <p>Gerar um novo invalida o anterior no mesmo instante: é o "alguém pôs o
 * link onde não devia" resolvido num clique.
 */
@Service
public class LinkPublicoService {

    /** Mais pequeno do que isto nunca foi um código nosso: poupa a ida à base de dados. */
    private static final int TAMANHO_MINIMO = 20;

    private final LigaRepository ligaRepository;

    public LinkPublicoService(LigaRepository ligaRepository) {
        this.ligaRepository = ligaRepository;
    }

    /** Liga o link com um código novo; se já havia um, deixa de servir. */
    @Transactional
    public String gerar(Liga liga) {
        String codigo = CodigosAleatorios.gerar();
        liga.setCodigoPublico(codigo);
        ligaRepository.guardarLiga(liga);
        return codigo;
    }

    @Transactional
    public void desligar(Liga liga) {
        liga.setCodigoPublico(null);
        ligaRepository.guardarLiga(liga);
    }

    /** A liga deste código, se o link estiver ligado. Um código mal formado não encontra nada. */
    public Optional<Liga> buscar(String codigo) {
        if (codigo == null || codigo.length() < TAMANHO_MINIMO || codigo.length() > 64
                || !codigo.matches("[A-Za-z0-9_-]+")) {
            return Optional.empty();
        }
        return ligaRepository.buscarPorCodigoPublico(codigo);
    }
}
