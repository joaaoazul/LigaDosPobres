package com.ligarecord.push;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;

/** Entrega por HTTP, cifrada (RFC 8291) e assinada (VAPID, RFC 8292). */
public class EnviadorPushHttp implements EnviadorPush {

    private static final Logger LOG = LoggerFactory.getLogger(EnviadorPushHttp.class);

    /** Um dia: uma dívida nova ainda interessa amanhã, já não interessa na semana que vem. */
    private static final int VALIDADE_SEGUNDOS = 24 * 60 * 60;

    private final Vapid vapid;
    private final HttpClient http;

    public EnviadorPushHttp(Vapid vapid) {
        this.vapid = vapid;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public boolean ligado() {
        return true;
    }

    @Override
    public String chavePublica() {
        return ChavesP256.paraBase64Url(vapid.getPublica());
    }

    @Override
    public Resultado enviar(String endpoint, String p256dh, String auth, byte[] mensagem) {
        if (!ServicosDePush.aceita(endpoint)) {
            return Resultado.EXPIRADA;
        }
        try {
            byte[] corpo = CifraWebPush.cifrar(ChavesP256.deBase64Url(p256dh), ChavesP256.deBase64Url(auth), mensagem);
            HttpRequest pedido = HttpRequest.newBuilder(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/octet-stream")
                    .header("Content-Encoding", "aes128gcm")
                    .header("TTL", String.valueOf(VALIDADE_SEGUNDOS))
                    .header("Urgency", "normal")
                    .header("Authorization", vapid.autorizacao(endpoint, Instant.now()))
                    .POST(HttpRequest.BodyPublishers.ofByteArray(corpo))
                    .build();
            int estado = http.send(pedido, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (estado == 404 || estado == 410) {
                return Resultado.EXPIRADA;
            }
            if (estado >= 200 && estado < 300) {
                return Resultado.ENTREGUE;
            }
            LOG.warn("O serviço de push respondeu {}.", estado);
            return Resultado.FALHOU;
        } catch (IllegalArgumentException e) {
            // Chaves estragadas na subscrição: nunca vão servir.
            return Resultado.EXPIRADA;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Resultado.FALHOU;
        } catch (Exception e) {
            LOG.warn("Falhou um envio de push: {}", e.getMessage());
            return Resultado.FALHOU;
        }
    }
}
