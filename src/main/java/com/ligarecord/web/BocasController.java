package com.ligarecord.web;

import com.ligarecord.domain.Gestor;
import com.ligarecord.domain.Liga;
import com.ligarecord.repository.GestorRepository;
import com.ligarecord.repository.LigaRepository;
import com.ligarecord.security.GestorAutenticado;
import com.ligarecord.service.BocasService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * As bocas de uma jornada, para o gestor da liga e para os treinadores dela:
 * o mesmo endereço para os dois, porque a conversa é uma só. Quem não está na
 * liga recebe 404, como se ela não existisse. Ver {@link BocasService}.
 */
@RestController
@RequestMapping("/api/bocas/{ligaId}")
public class BocasController {

    public record NovaBoca(String texto) {
    }

    private final BocasService bocasService;
    private final LigaRepository ligaRepository;
    private final GestorRepository gestorRepository;

    public BocasController(BocasService bocasService, LigaRepository ligaRepository, GestorRepository gestorRepository) {
        this.bocasService = bocasService;
        this.ligaRepository = ligaRepository;
        this.gestorRepository = gestorRepository;
    }

    @GetMapping("/jornadas/{jornadaId}")
    @Transactional(readOnly = true)
    public BocasService.Conversa conversa(@AuthenticationPrincipal GestorAutenticado autenticado,
                                          @PathVariable UUID ligaId, @PathVariable UUID jornadaId) {
        return bocasService.conversa(liga(ligaId), jornadaId, conta(autenticado));
    }

    @PostMapping("/jornadas/{jornadaId}")
    @Transactional
    public ResponseEntity<BocasService.BocaVista> escrever(@AuthenticationPrincipal GestorAutenticado autenticado,
                                                           @PathVariable UUID ligaId, @PathVariable UUID jornadaId,
                                                           @RequestBody NovaBoca pedido) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(bocasService.escrever(liga(ligaId), jornadaId, conta(autenticado),
                        pedido == null ? null : pedido.texto()));
    }

    @DeleteMapping("/bocas/{bocaId}")
    @Transactional
    public ResponseEntity<Void> apagar(@AuthenticationPrincipal GestorAutenticado autenticado,
                                       @PathVariable UUID ligaId, @PathVariable UUID bocaId) {
        bocasService.apagar(liga(ligaId), bocaId, conta(autenticado));
        return ResponseEntity.noContent().build();
    }

    /** Liga ou desliga a reação desta conta; devolve as reações da boca como ficaram. */
    @PutMapping("/bocas/{bocaId}/reacoes/{codigo}")
    @Transactional
    public List<BocasService.Reacao> reagir(@AuthenticationPrincipal GestorAutenticado autenticado,
                                            @PathVariable UUID ligaId, @PathVariable UUID bocaId,
                                            @PathVariable String codigo) {
        return bocasService.reagir(liga(ligaId), bocaId, conta(autenticado), codigo);
    }

    private Liga liga(UUID ligaId) {
        return ligaRepository.buscarPorId(ligaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Liga não encontrada."));
    }

    private Gestor conta(GestorAutenticado autenticado) {
        return gestorRepository.buscarPorId(autenticado.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Conta não encontrada."));
    }
}
