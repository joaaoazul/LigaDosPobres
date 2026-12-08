package com.ligarecord.service;

import com.ligarecord.domain.Gestor;
import com.ligarecord.domain.SubscricaoPush;
import com.ligarecord.push.ChavesP256;
import com.ligarecord.repository.GestorRepositoryImpl;
import com.ligarecord.repository.SubscricaoPushRepositoryImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.security.interfaces.ECPublicKey;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SubscricoesPushServiceTest {

    private static final String P256DH =
            ChavesP256.paraBase64Url(ChavesP256.crua((ECPublicKey) ChavesP256.gerar().getPublic()));
    private static final String AUTH = ChavesP256.paraBase64Url(new byte[16]);
    private static final String FCM = "https://fcm.googleapis.com/fcm/send/abc";

    private GestorRepositoryImpl gestores;
    private SubscricaoPushRepositoryImpl subscricoes;
    private SubscricoesPushService servico;
    private Gestor rui;
    private Gestor ana;

    @BeforeEach
    void setUp() {
        gestores = new GestorRepositoryImpl();
        subscricoes = new SubscricaoPushRepositoryImpl();
        servico = new SubscricoesPushService(gestores, subscricoes);
        rui = gestores.guardar(new Gestor(UUID.randomUUID(), "rui@exemplo.pt", "x", "Rui"));
        ana = gestores.guardar(new Gestor(UUID.randomUUID(), "ana@exemplo.pt", "x", "Ana"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://fcm.googleapis.com/fcm/send/abc",
            "https://updates.push.services.mozilla.com/wpush/v2/abc",
            "https://wns2-db5p.notify.windows.com/w/?token=abc",
            "https://web.push.apple.com/abc"})
    void aceitaOsServicosDosBrowsers(String endpoint) {
        servico.registar(rui.getId(), endpoint, P256DH, AUTH);
        assertEquals(1, servico.contar(rui.getId()));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://fcm.googleapis.com/fcm/send/abc",
            "https://localhost/push",
            "https://169.254.169.254/latest/meta-data",
            "https://fcm.googleapis.com.atacante.pt/x",
            "https://atacantegoogleapis.com/x",
            "https://fcm.googleapis.com:8443/x",
            "https://user@fcm.googleapis.com/x",
            "nada"})
    void recusaQualquerOutroEndereco(String endpoint) {
        assertThrows(IllegalArgumentException.class, () -> servico.registar(rui.getId(), endpoint, P256DH, AUTH));
        assertEquals(0, servico.contar(rui.getId()));
    }

    @Test
    void recusaChavesInvalidas() {
        assertThrows(IllegalArgumentException.class, () -> servico.registar(rui.getId(), FCM, "lixo", AUTH));
        assertThrows(IllegalArgumentException.class,
                () -> servico.registar(rui.getId(), FCM, P256DH, ChavesP256.paraBase64Url(new byte[8])));
    }

    @Test
    void oMesmoAparelhoNaoSeRepeteEPassaParaQuemLaEsta() {
        servico.registar(rui.getId(), FCM, P256DH, AUTH);
        servico.registar(rui.getId(), FCM, P256DH, AUTH);
        assertEquals(1, servico.contar(rui.getId()));

        servico.registar(ana.getId(), FCM, P256DH, AUTH);
        assertEquals(0, servico.contar(rui.getId()));
        assertEquals(1, servico.contar(ana.getId()));
    }

    @Test
    void guardaNoMaximoDezAparelhosPorConta() {
        for (int i = 0; i < SubscricoesPushService.MAXIMO_POR_CONTA + 3; i++) {
            servico.registar(rui.getId(), FCM + i, P256DH, AUTH);
        }
        assertEquals(SubscricoesPushService.MAXIMO_POR_CONTA, servico.contar(rui.getId()));
        assertTrue(subscricoes.buscarPorEndpoint(FCM + (SubscricoesPushService.MAXIMO_POR_CONTA + 2)).isPresent(),
                "fica o mais recente");
    }

    @Test
    void naoSeDesligaOAparelhoDeOutraConta() {
        servico.registar(ana.getId(), FCM, P256DH, AUTH);

        servico.remover(rui.getId(), FCM);
        assertEquals(1, servico.contar(ana.getId()));

        servico.remover(ana.getId(), FCM);
        assertEquals(0, servico.contar(ana.getId()));
    }

    @Test
    void contaQueNaoExisteNaoRegista() {
        assertThrows(RuntimeException.class, () -> servico.registar(UUID.randomUUID(), FCM, P256DH, AUTH));
        assertTrue(subscricoes.buscarPorEndpoint(FCM).map(SubscricaoPush::getId).isEmpty());
    }
}
