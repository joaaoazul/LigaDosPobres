package com.ligarecord.push;

import java.math.BigInteger;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;

/**
 * A identificação do servidor perante o serviço de push (RFC 8292).
 *
 * <p>Cada envio leva um JWT assinado com a chave privada VAPID. O browser
 * subscreveu-se com a chave pública correspondente, por isso o serviço de push
 * só aceita mensagens para essa subscrição de quem tem a privada: alguém que
 * roubasse a lista de subscrições não conseguia mandar nada com ela.
 */
public final class Vapid {

    private final ECPrivateKey privada;
    private final byte[] publica;
    private final String assunto;

    public Vapid(byte[] publica, byte[] privada, String assunto) {
        this.publica = publica.clone();
        this.privada = ChavesP256.privada(privada);
        this.assunto = assunto;
        // Falha já, no arranque, se as duas chaves não forem do mesmo par: era
        // pior descobrir isso pelos envios recusados um a um.
        ChavesP256.publica(publica);
    }

    public byte[] getPublica() {
        return publica.clone();
    }

    /** O valor do cabeçalho Authorization para um envio a este endereço. */
    public String autorizacao(String endpoint, Instant agora) {
        URI uri = URI.create(endpoint);
        String audiencia = uri.getScheme() + "://" + uri.getHost() + (uri.getPort() > 0 ? ":" + uri.getPort() : "");
        long expira = agora.plus(Duration.ofHours(12)).getEpochSecond();

        String cabecalho = base64Url("{\"typ\":\"JWT\",\"alg\":\"ES256\"}");
        String corpo = base64Url("{\"aud\":\"" + json(audiencia) + "\",\"exp\":" + expira
                + ",\"sub\":\"" + json(assunto) + "\"}");
        String assinado = cabecalho + "." + corpo;
        try {
            Signature es256 = Signature.getInstance("SHA256withECDSA");
            es256.initSign(privada);
            es256.update(assinado.getBytes(StandardCharsets.US_ASCII));
            String assinatura = ChavesP256.paraBase64Url(derParaCru(es256.sign()));
            return "vapid t=" + assinado + "." + assinatura + ", k=" + ChavesP256.paraBase64Url(publica);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Não foi possível assinar o pedido de push.", e);
        }
    }

    /** O Java assina em DER; o JWT quer R e S lado a lado, 32 bytes cada. */
    static byte[] derParaCru(byte[] der) {
        int i = 2;
        if ((der[1] & 0xff) > 0x80) {
            i += (der[1] & 0xff) - 0x80;
        }
        int tamanhoR = der[i + 1];
        BigInteger r = new BigInteger(1, Arrays.copyOfRange(der, i + 2, i + 2 + tamanhoR));
        i = i + 2 + tamanhoR;
        int tamanhoS = der[i + 1];
        BigInteger s = new BigInteger(1, Arrays.copyOfRange(der, i + 2, i + 2 + tamanhoS));
        byte[] cru = new byte[64];
        ChavesP256.copiar32(r, cru, 0);
        ChavesP256.copiar32(s, cru, 32);
        return cru;
    }

    private static String base64Url(String texto) {
        return ChavesP256.paraBase64Url(texto.getBytes(StandardCharsets.UTF_8));
    }

    private static String json(String texto) {
        return texto.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
