package com.ligarecord.service;

import com.ligarecord.domain.Gestor;
import com.ligarecord.domain.SubscricaoPush;
import com.ligarecord.push.ChavesP256;
import com.ligarecord.push.ServicosDePush;
import com.ligarecord.repository.GestorRepository;
import com.ligarecord.repository.SubscricaoPushRepository;
import com.ligarecord.web.RecursoNaoEncontradoException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Ligar e desligar as notificações num aparelho. */
@Service
public class SubscricoesPushService {

    /** Mais do que isto numa conta é lixo de aparelhos antigos: saem os mais velhos. */
    static final int MAXIMO_POR_CONTA = 10;

    private final GestorRepository gestorRepository;
    private final SubscricaoPushRepository subscricoes;

    public SubscricoesPushService(GestorRepository gestorRepository, SubscricaoPushRepository subscricoes) {
        this.gestorRepository = gestorRepository;
        this.subscricoes = subscricoes;
    }

    /**
     * Regista o aparelho para esta conta. O mesmo aparelho outra vez (o
     * browser volta a mandá-lo a cada visita) só atualiza; se estava noutra
     * conta, passa para esta, que é quem lá está agora.
     */
    @Transactional
    public void registar(UUID gestorId, String endpoint, String p256dh, String auth) {
        if (!ServicosDePush.aceita(endpoint)) {
            throw new IllegalArgumentException("Este endereço de notificações não é de um browser conhecido.");
        }
        validarChaves(p256dh, auth);
        Gestor gestor = gestorRepository.buscarPorId(gestorId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Conta não encontrada."));

        subscricoes.buscarPorEndpoint(endpoint).ifPresentOrElse(
                existente -> {
                    existente.renovar(gestor, p256dh, auth);
                    subscricoes.guardar(existente);
                },
                () -> subscricoes.guardar(new SubscricaoPush(UUID.randomUUID(), gestor, endpoint, p256dh, auth)));

        List<SubscricaoPush> daConta = subscricoes.listarDoGestor(gestorId);
        for (int i = 0; i < daConta.size() - MAXIMO_POR_CONTA; i++) {
            subscricoes.apagar(daConta.get(i));
        }
    }

    /** Desliga este aparelho. Um aparelho de outra conta não é tocado. */
    @Transactional
    public void remover(UUID gestorId, String endpoint) {
        if (endpoint == null) {
            return;
        }
        subscricoes.buscarPorEndpoint(endpoint)
                .filter(s -> s.getGestor().getId().equals(gestorId))
                .ifPresent(subscricoes::apagar);
    }

    /** Quantos aparelhos desta conta recebem notificações. */
    @Transactional(readOnly = true)
    public int contar(UUID gestorId) {
        return subscricoes.listarDoGestor(gestorId).size();
    }

    private static void validarChaves(String p256dh, String auth) {
        try {
            ChavesP256.publica(ChavesP256.deBase64Url(p256dh));
            if (ChavesP256.deBase64Url(auth).length != 16) {
                throw new IllegalArgumentException();
            }
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("As chaves das notificações deste browser não são válidas.");
        }
    }
}
