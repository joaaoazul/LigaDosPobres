package com.ligarecord.web;

import com.ligarecord.domain.Liga;
import com.ligarecord.repository.LigaRepository;
import com.ligarecord.security.GestorAutenticado;
import com.ligarecord.service.LinkPublicoService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * O gestor liga, troca e desliga o link público da classificação. A página
 * que o link abre está em {@link PublicoController}.
 *
 * <p>Também numa liga terminada: a classificação final é a que mais se quer
 * partilhar.
 */
@RestController
@RequestMapping("/api/ligas/{ligaId}/link-publico")
public class LinkPublicoController {

    public record LinkPublicoDto(String codigo) {
    }

    private final LigaRepository ligaRepository;
    private final LinkPublicoService linkPublico;

    public LinkPublicoController(LigaRepository ligaRepository, LinkPublicoService linkPublico) {
        this.ligaRepository = ligaRepository;
        this.linkPublico = linkPublico;
    }

    /** Liga o link, ou troca-o por um novo: o anterior deixa de servir. */
    @PostMapping
    @Transactional
    public LinkPublicoDto gerar(@AuthenticationPrincipal GestorAutenticado autenticado, @PathVariable UUID ligaId) {
        return new LinkPublicoDto(linkPublico.gerar(liga(autenticado, ligaId)));
    }

    @DeleteMapping
    @Transactional
    public ResponseEntity<Void> desligar(@AuthenticationPrincipal GestorAutenticado autenticado,
                                         @PathVariable UUID ligaId) {
        linkPublico.desligar(liga(autenticado, ligaId));
        return ResponseEntity.noContent().build();
    }

    private Liga liga(GestorAutenticado autenticado, UUID ligaId) {
        return ligaRepository.buscarPorIdEGestor(ligaId, autenticado.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Liga não encontrada."));
    }
}
