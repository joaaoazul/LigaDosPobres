package com.ligarecord.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Geração dos códigos que valem por uma credencial: convites de gestor, de
 * treinador, e o link de recuperação de password.
 *
 * <p>Cada um deles dá acesso a alguma coisa a quem o tiver. O tamanho está aqui
 * num sítio só para não haver um gerado com menos entropia do que o outro por
 * distração.
 */
final class CodigosAleatorios {

    /** 24 bytes: demasiado grande para ser adivinhado por tentativa e erro. */
    private static final int BYTES = 24;

    private static final SecureRandom ALEATORIO = new SecureRandom();

    private CodigosAleatorios() {
    }

    static String gerar() {
        byte[] bytes = new byte[BYTES];
        ALEATORIO.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * SHA-256 em hexadecimal, para os códigos que só se guardam em resumo
     * (recuperação de password, confirmação de email). Não é BCrypt porque o
     * código tem 24 bytes aleatórios e é procurado pelo resumo.
     */
    static String resumo(String codigo) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(sha.digest(codigo.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 tem de existir em qualquer JVM.", e);
        }
    }
}
