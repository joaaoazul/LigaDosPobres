package com.ligarecord.service;

import com.ligarecord.domain.Liga;

import java.math.BigInteger;
import java.util.Locale;

/**
 * Valida, normaliza e escreve os dados de pagamento de uma liga: IBAN, número
 * MB Way e uma nota livre.
 *
 * <p>São mostrados a treinadores que vão transferir dinheiro com eles, por
 * isso um engano custa dinheiro a alguém. O IBAN é verificado pelo dígito de
 * controlo (mod 97): apanha praticamente todas as gralhas de um algarismo e
 * todas as trocas de dois vizinhos. O MB Way tem de ser um telemóvel
 * português, que é o que a app do MB Way aceita.
 */
public final class DadosDePagamento {

    public static final int MAXIMO_NOTA = 500;

    /** Já validados e normalizados, prontos a guardar; campos vazios são {@code null}. */
    public record Normalizados(String iban, String mbway, String nota) {
    }

    private DadosDePagamento() {
    }

    public static Normalizados normalizar(String iban, String mbway, String nota) {
        return new Normalizados(normalizarIban(iban), normalizarMbway(mbway), normalizarNota(nota));
    }

    /** "pt50 0002 0123..." -> "PT50000201231234567890154". */
    static String normalizarIban(String iban) {
        if (iban == null || iban.isBlank()) {
            return null;
        }
        String limpo = iban.replaceAll("[\\s.-]", "").toUpperCase(Locale.ROOT);
        if (!limpo.matches("[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}")) {
            throw new IllegalArgumentException("O IBAN não tem o formato certo: duas letras do país, dois algarismos de "
                    + "controlo e o resto do número.");
        }
        if (limpo.startsWith("PT") && limpo.length() != 25) {
            throw new IllegalArgumentException("Um IBAN português tem 25 caracteres (PT50 e 21 algarismos).");
        }
        if (!digitoDeControloCerto(limpo)) {
            throw new IllegalArgumentException("O IBAN não bate certo com o dígito de controlo. Confirma se não há "
                    + "nenhum algarismo trocado.");
        }
        return limpo;
    }

    /** A regra ISO 13616: as quatro primeiras para o fim, letras para números, resto de 97 igual a 1. */
    private static boolean digitoDeControloCerto(String iban) {
        String rodado = iban.substring(4) + iban.substring(0, 4);
        StringBuilder numeros = new StringBuilder();
        for (char c : rodado.toCharArray()) {
            numeros.append(Character.isLetter(c) ? String.valueOf(c - 'A' + 10) : String.valueOf(c));
        }
        return new BigInteger(numeros.toString()).mod(BigInteger.valueOf(97)).intValue() == 1;
    }

    /** "+351 912 345 678" -> "912345678". */
    static String normalizarMbway(String mbway) {
        if (mbway == null || mbway.isBlank()) {
            return null;
        }
        String limpo = mbway.replaceAll("[\\s.()-]", "");
        if (limpo.startsWith("+351")) {
            limpo = limpo.substring(4);
        } else if (limpo.startsWith("00351")) {
            limpo = limpo.substring(5);
        }
        if (!limpo.matches("9[1236][0-9]{7}")) {
            throw new IllegalArgumentException("O MB Way tem de ser um telemóvel português: 9 algarismos, a começar "
                    + "por 91, 92, 93 ou 96.");
        }
        return limpo;
    }

    static String normalizarNota(String nota) {
        if (nota == null || nota.isBlank()) {
            return null;
        }
        String limpa = nota.strip();
        if (limpa.length() > MAXIMO_NOTA) {
            throw new IllegalArgumentException("A nota sobre o pagamento tem no máximo " + MAXIMO_NOTA + " caracteres.");
        }
        return limpa;
    }

    /** "PT50 0002 0123 1234 5678 9015 4", para ler e para copiar à mão. */
    public static String ibanLegivel(String iban) {
        return iban == null ? null : iban.replaceAll("(.{4})(?!$)", "$1 ");
    }

    /** "912 345 678". */
    public static String mbwayLegivel(String mbway) {
        return mbway == null ? null : mbway.replaceAll("(\\d{3})(\\d{3})(\\d{3})", "$1 $2 $3");
    }

    /**
     * As instruções em texto, para os emails: uma linha por meio de
     * pagamento, e a nota no fim. {@code null} se a liga não tiver nenhum.
     */
    public static String comoPagar(Liga liga) {
        StringBuilder texto = new StringBuilder();
        if (liga.getPagamentoIban() != null) {
            texto.append("IBAN: ").append(ibanLegivel(liga.getPagamentoIban())).append('\n');
        }
        if (liga.getPagamentoMbway() != null) {
            texto.append("MB Way: ").append(mbwayLegivel(liga.getPagamentoMbway())).append('\n');
        }
        if (liga.getPagamentoNota() != null) {
            texto.append(liga.getPagamentoNota()).append('\n');
        }
        return texto.isEmpty() ? null : texto.toString().strip();
    }
}
