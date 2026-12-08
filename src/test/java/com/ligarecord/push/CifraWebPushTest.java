package com.ligarecord.push;

import org.junit.jupiter.api.Test;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;

import static com.ligarecord.push.ChavesP256.deBase64Url;
import static org.junit.jupiter.api.Assertions.*;

class CifraWebPushTest {

    // RFC 8291, apêndice A: o exemplo da própria norma.
    private static final String MENSAGEM = "When I grow up, I want to be a watermelon";
    private static final String AS_PRIVADA = "yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw";
    private static final String AS_PUBLICA =
            "BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8";
    private static final String UA_PRIVADA = "q1dXpw3UpT5VOmu_cf_v6ih07Aems3njxI-JWgLcM94";
    private static final String UA_PUBLICA =
            "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4";
    private static final String SEGREDO = "BTBZMqHH6r4Tts7J_aSIgg";
    private static final String SAL = "DGv6ra1nlYgDCS1FRnbzlw";
    private static final String ESPERADO = "DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZ"
            + "IIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN";

    private static KeyPair par(String privada, String publica) {
        return new KeyPair(ChavesP256.publica(deBase64Url(publica)), ChavesP256.privada(deBase64Url(privada)));
    }

    @Test
    void cifraIgualAoExemploDoRfc8291() {
        byte[] cifrado = CifraWebPush.cifrar(deBase64Url(UA_PUBLICA), deBase64Url(SEGREDO),
                MENSAGEM.getBytes(StandardCharsets.UTF_8), par(AS_PRIVADA, AS_PUBLICA), deBase64Url(SAL));

        assertEquals(ESPERADO, ChavesP256.paraBase64Url(cifrado));
    }

    @Test
    void oBrowserConsegueDecifrarUmaMensagemComChavesAleatorias() throws Exception {
        KeyPair browser = ChavesP256.gerar();
        byte[] segredo = new byte[16];
        new java.security.SecureRandom().nextBytes(segredo);
        byte[] publica = ChavesP256.crua((ECPublicKey) browser.getPublic());
        String texto = "{\"titulo\":\"Liga do Café: Alfa deve 1,50 €\"}";

        byte[] cifrado = CifraWebPush.cifrar(publica, segredo, texto.getBytes(StandardCharsets.UTF_8));

        assertEquals(texto, decifrar(cifrado, (ECPrivateKey) browser.getPrivate(), publica, segredo));
    }

    /** O lado do browser, escrito a partir do RFC, para conferir a ida e volta. */
    private static String decifrar(byte[] corpo, ECPrivateKey privada, byte[] publica, byte[] segredo)
            throws Exception {
        ByteBuffer b = ByteBuffer.wrap(corpo);
        byte[] sal = new byte[16];
        b.get(sal);
        b.getInt();
        byte[] chaveDoServidor = new byte[b.get()];
        b.get(chaveDoServidor);
        byte[] cifrado = new byte[b.remaining()];
        b.get(cifrado);

        KeyAgreement acordo = KeyAgreement.getInstance("ECDH");
        acordo.init(privada);
        acordo.doPhase(ChavesP256.publica(chaveDoServidor), true);
        byte[] info = CifraWebPush.juntar("WebPush: info\0".getBytes(StandardCharsets.US_ASCII), publica, chaveDoServidor);
        byte[] ikm = CifraWebPush.hkdf(segredo, acordo.generateSecret(), info, 32);
        byte[] cek = CifraWebPush.hkdf(sal, ikm, "Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII), 16);
        byte[] nonce = CifraWebPush.hkdf(sal, ikm, "Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII), 12);

        Cipher aes = Cipher.getInstance("AES/GCM/NoPadding");
        aes.init(Cipher.DECRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(128, nonce));
        byte[] claro = aes.doFinal(cifrado);
        assertEquals(0x02, claro[claro.length - 1], "o último registo acaba no delimitador 0x02");
        return new String(Arrays.copyOf(claro, claro.length - 1), StandardCharsets.UTF_8);
    }

    @Test
    void recusaUmaChaveDoBrowserQueNaoEstaNaCurva() {
        byte[] falsa = deBase64Url(UA_PUBLICA);
        falsa[40] ^= 1;
        assertThrows(IllegalArgumentException.class,
                () -> CifraWebPush.cifrar(falsa, deBase64Url(SEGREDO), new byte[]{1}));
    }

    @Test
    void oJwtDoVapidVerificaComAChavePublica() throws Exception {
        KeyPair vapid = ChavesP256.gerar();
        byte[] publica = ChavesP256.crua((ECPublicKey) vapid.getPublic());
        Vapid servidor = new Vapid(publica, ChavesP256.escalar((ECPrivateKey) vapid.getPrivate()),
                "https://minhaquota.com");

        String cabecalho = servidor.autorizacao("https://fcm.googleapis.com/fcm/send/abc", Instant.EPOCH);

        assertTrue(cabecalho.startsWith("vapid t="));
        assertTrue(cabecalho.endsWith(", k=" + ChavesP256.paraBase64Url(publica)));
        String jwt = cabecalho.substring("vapid t=".length(), cabecalho.indexOf(", k="));
        String[] partes = jwt.split("[.]");
        String corpo = new String(Base64.getUrlDecoder().decode(partes[1]), StandardCharsets.UTF_8);
        assertEquals("{\"aud\":\"https://fcm.googleapis.com\",\"exp\":43200,\"sub\":\"https://minhaquota.com\"}", corpo);

        Signature verificar = Signature.getInstance("SHA256withECDSAinP1363Format");
        verificar.initVerify(vapid.getPublic());
        verificar.update((partes[0] + "." + partes[1]).getBytes(StandardCharsets.US_ASCII));
        assertTrue(verificar.verify(Base64.getUrlDecoder().decode(partes[2])));
    }

    @Test
    void asChavesVoltamAoMesmoFormatoCru() {
        KeyPair p = par(UA_PRIVADA, UA_PUBLICA);
        assertEquals(UA_PUBLICA, ChavesP256.paraBase64Url(ChavesP256.crua((ECPublicKey) p.getPublic())));
        assertEquals(UA_PRIVADA, ChavesP256.paraBase64Url(ChavesP256.escalar((ECPrivateKey) p.getPrivate())));
    }
}
