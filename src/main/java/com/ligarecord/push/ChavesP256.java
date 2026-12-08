package com.ligarecord.push;

import java.math.BigInteger;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.util.Arrays;
import java.util.Base64;

/**
 * Chaves P-256 no formato que o Web Push usa: a pública em 65 bytes "crus"
 * (0x04, X, Y) e a privada nos 32 bytes do escalar, ambas em base64url. O
 * Java só fala X.509 e PKCS#8, por isso a conversão vive aqui, num sítio só.
 */
public final class ChavesP256 {

    private static final ECParameterSpec P256;

    static {
        try {
            AlgorithmParameters parametros = AlgorithmParameters.getInstance("EC");
            parametros.init(new ECGenParameterSpec("secp256r1"));
            P256 = parametros.getParameterSpec(ECParameterSpec.class);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("A curva P-256 tem de existir em qualquer JVM.", e);
        }
    }

    private ChavesP256() {
    }

    public static KeyPair gerar() {
        try {
            KeyPairGenerator gerador = KeyPairGenerator.getInstance("EC");
            gerador.initialize(new ECGenParameterSpec("secp256r1"));
            return gerador.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public static ECPublicKey publica(byte[] crua) {
        if (crua.length != 65 || crua[0] != 0x04) {
            throw new IllegalArgumentException("Chave pública P-256 inválida.");
        }
        BigInteger x = new BigInteger(1, Arrays.copyOfRange(crua, 1, 33));
        BigInteger y = new BigInteger(1, Arrays.copyOfRange(crua, 33, 65));
        // O KeyFactory aceita um ponto qualquer; confere-se aqui que está na
        // curva (y² = x³ + ax + b mod p), para uma chave falsa ser recusada
        // logo ao subscrever e não só no primeiro envio.
        java.security.spec.ECFieldFp campo = (java.security.spec.ECFieldFp) P256.getCurve().getField();
        BigInteger p = campo.getP();
        BigInteger esquerda = y.multiply(y).mod(p);
        BigInteger direita = x.pow(3).add(P256.getCurve().getA().multiply(x)).add(P256.getCurve().getB()).mod(p);
        if (x.compareTo(p) >= 0 || y.compareTo(p) >= 0 || !esquerda.equals(direita)) {
            throw new IllegalArgumentException("Chave pública P-256 inválida.");
        }
        try {
            return (ECPublicKey) KeyFactory.getInstance("EC")
                    .generatePublic(new ECPublicKeySpec(new ECPoint(x, y), P256));
        } catch (GeneralSecurityException e) {
            // Um ponto fora da curva cai aqui: é tão inválido como o tamanho errado.
            throw new IllegalArgumentException("Chave pública P-256 inválida.", e);
        }
    }

    public static ECPrivateKey privada(byte[] escalar) {
        try {
            return (ECPrivateKey) KeyFactory.getInstance("EC")
                    .generatePrivate(new ECPrivateKeySpec(new BigInteger(1, escalar), P256));
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("Chave privada P-256 inválida.", e);
        }
    }

    public static byte[] crua(ECPublicKey chave) {
        byte[] resultado = new byte[65];
        resultado[0] = 0x04;
        copiar32(chave.getW().getAffineX(), resultado, 1);
        copiar32(chave.getW().getAffineY(), resultado, 33);
        return resultado;
    }

    public static byte[] escalar(ECPrivateKey chave) {
        byte[] resultado = new byte[32];
        copiar32(chave.getS(), resultado, 0);
        return resultado;
    }

    /** Um inteiro sem sinal em exatamente 32 bytes, com zeros à esquerda. */
    static void copiar32(BigInteger valor, byte[] destino, int inicio) {
        byte[] b = valor.toByteArray();
        int origem = Math.max(0, b.length - 32);
        int tamanho = b.length - origem;
        System.arraycopy(b, origem, destino, inicio + 32 - tamanho, tamanho);
    }

    public static byte[] deBase64Url(String texto) {
        return Base64.getUrlDecoder().decode(texto.trim().replace("=", ""));
    }

    public static String paraBase64Url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
