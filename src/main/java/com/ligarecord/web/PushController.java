package com.ligarecord.web;

import com.ligarecord.push.EnviadorPush;
import com.ligarecord.security.GestorAutenticado;
import com.ligarecord.service.SubscricoesPushService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** As notificações push de quem tem sessão: ligar e desligar num aparelho. */
@RestController
@RequestMapping("/api/push")
public class PushController {

    public record ChaveDto(boolean ligado, String chave, int aparelhos) {
    }

    public record Chaves(String p256dh, String auth) {
    }

    /** O que o browser devolve de pushManager.subscribe(), tal e qual. */
    public record SubscricaoRequest(String endpoint, Chaves keys) {
    }

    public record RemoverRequest(String endpoint) {
    }

    private final EnviadorPush enviador;
    private final SubscricoesPushService servico;

    public PushController(EnviadorPush enviador, SubscricoesPushService servico) {
        this.enviador = enviador;
        this.servico = servico;
    }

    /** A chave pública VAPID, e se o push está ligado neste servidor. */
    @GetMapping("/chave")
    public ChaveDto chave(@AuthenticationPrincipal GestorAutenticado autenticado) {
        return new ChaveDto(enviador.ligado(), enviador.chavePublica(), servico.contar(autenticado.getId()));
    }

    @PostMapping("/subscricoes")
    public ResponseEntity<Void> subscrever(@AuthenticationPrincipal GestorAutenticado autenticado,
                                           @RequestBody SubscricaoRequest pedido) {
        if (!enviador.ligado()) {
            throw new IllegalStateException("As notificações não estão ligadas neste servidor.");
        }
        if (pedido.keys() == null) {
            throw new IllegalArgumentException("Faltam as chaves da subscrição.");
        }
        servico.registar(autenticado.getId(), pedido.endpoint(), pedido.keys().p256dh(), pedido.keys().auth());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/subscricoes")
    public ResponseEntity<Void> remover(@AuthenticationPrincipal GestorAutenticado autenticado,
                                        @RequestBody RemoverRequest pedido) {
        servico.remover(autenticado.getId(), pedido.endpoint());
        return ResponseEntity.noContent().build();
    }
}
