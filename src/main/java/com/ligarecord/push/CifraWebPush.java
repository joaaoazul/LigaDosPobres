package com.ligarecord.push;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.SecureRandom;
import java.security.interfaces.ECPublicKey;

/**
 * A cifra das mensagens Web Push (RFC 8291, com o "aes128gcm" do RFC 8188).
 *
 * <p>O serviço de push (Google, Mozilla, Apple, Microsoft) passa a mensagem ao
 * telemóvel sem a conseguir ler: só o browser que se subscreveu tem a chave
 * privada que a abre. Por isso o texto da notificação, que fala de dívidas e
 * nomes, não fica à vista de quem a transporta.
 *
 * <p>Escrita à mão, com o que o Java já traz, em vez de uma biblioteca: são
 * umas dezenas de linhas, e o teste confere-as com o exemplo do próprio RFC.
 */
public final class CifraWebPush {

    private static final int TAMANHO_DO_REGISTO = 4096;
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private CifraWebPush() {
    }

    /** Cifra para a subscrição com esta chave pública e este segredo. */
    public static byte[] cifrar(byte[] chaveDoBrowser, byte[] segredoDeAutenticacao, byte[] mensagem) {
        byte[] sal = new byte[16];
        ALEATORIO.nextBytes(sal);
        return cifrar(chaveDoBrowser, segredoDeAutenticacao, mensagem, ChavesP256.gerar(), sal);
    }

    /** Com a chave efémera e o sal dados: só para o teste com o exemplo do RFC. */
    static byte[] cifrar(byte[] chaveDoBrowser, byte[] segredoDeAutenticacao, byte[] mensagem,
                         KeyPair efemera, byte[] sal) {
        // O registo leva a mensagem, o delimitador 0x02 e a etiqueta do GCM.
        if (mensagem.length + 1 + 16 > TAMANHO_DO_REGISTO - 86) {
            throw new IllegalArgumentException("Mensagem de push grande demais.");
        }
        try {
            ECPublicKey doBrowser = ChavesP256.publica(chaveDoBrowser);
            byte[] nossa = ChavesP256.crua((ECPublicKey) efemera.getPublic());

            KeyAgreement acordo = KeyAgreement.getInstance("ECDH");
            acordo.init(efemera.getPrivate());
            acordo.doPhase(doBrowser, true);
            byte[] segredoPartilhado = acordo.generateSecret();

            byte[] infoDaChave = juntar("WebPush: info\0".getBytes(StandardCharsets.US_ASCII), chaveDoBrowser, nossa);
            byte[] ikm = hkdf(segredoDeAutenticacao, segredoPartilhado, infoDaChave, 32);

            byte[] prk = extrair(sal, ikm);
            byte[] cek = expandir(prk, "Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII), 16);
            byte[] nonce = expandir(prk, "Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII), 12);

            Cipher aes = Cipher.getInstance("AES/GCM/NoPadding");
            aes.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(128, nonce));
            byte[] cifrado = aes.doFinal(juntar(mensagem, new byte[]{0x02}));

            ByteBuffer cabecalho = ByteBuffer.allocate(16 + 4 + 1 + nossa.length);
            cabecalho.put(sal).putInt(TAMANHO_DO_REGISTO).put((byte) nossa.length).put(nossa);
            return juntar(cabecalho.array(), cifrado);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Não foi possível cifrar a mensagem de push.", e);
        }
    }

    static byte[] hkdf(byte[] sal, byte[] ikm, byte[] info, int tamanho) throws GeneralSecurityException {
        return expandir(extrair(sal, ikm), info, tamanho);
    }

    private static byte[] extrair(byte[] sal, byte[] ikm) throws GeneralSecurityException {
        Mac hmac = Mac.getInstance("HmacSHA256");
        hmac.init(new SecretKeySpec(sal, "HmacSHA256"));
        return hmac.doFinal(ikm);
    }

    /** Uma volta só do HKDF-Expand chega: nunca se pede mais de 32 bytes. */
    private static byte[] expandir(byte[] prk, byte[] info, int tamanho) throws GeneralSecurityException {
        Mac hmac = Mac.getInstance("HmacSHA256");
        hmac.init(new SecretKeySpec(prk, "HmacSHA256"));
        hmac.update(info);
        hmac.update((byte) 1);
        byte[] t = hmac.doFinal();
        byte[] resultado = new byte[tamanho];
        System.arraycopy(t, 0, resultado, 0, tamanho);
        return resultado;
    }

    static byte[] juntar(byte[]... partes) {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        for (byte[] parte : partes) {
            saida.writeBytes(parte);
        }
        return saida.toByteArray();
    }
}
