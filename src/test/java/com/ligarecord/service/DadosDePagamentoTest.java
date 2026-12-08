package com.ligarecord.service;

import com.ligarecord.domain.Gestor;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.enums.EstadoLiga;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DadosDePagamentoTest {

    /** O IBAN de exemplo do Banco de Portugal: válido, de ninguém. */
    private static final String IBAN_EXEMPLO = "PT50000201231234567890154";

    @Test
    void ibanComEspacosMinusculasETabulacoesFicaNormalizado() {
        assertEquals(IBAN_EXEMPLO, DadosDePagamento.normalizarIban(" pt50 0002 0123\t1234-5678.9015 4\n"));
    }

    @Test
    void ibanEstrangeiroValidoPassa() {
        assertEquals("DE89370400440532013000", DadosDePagamento.normalizarIban("DE89 3704 0044 0532 0130 00"));
    }

    @Test
    void umAlgarismoTrocadoEApanhado() {
        assertThrows(IllegalArgumentException.class, () -> DadosDePagamento.normalizarIban("PT50000201231234567890145"));
        assertThrows(IllegalArgumentException.class, () -> DadosDePagamento.normalizarIban("PT50000201231234567890155"));
    }

    @Test
    void ibanPortuguesComTamanhoErradoOuFormatoMauERecusado() {
        assertThrows(IllegalArgumentException.class, () -> DadosDePagamento.normalizarIban("PT5000020123123456789015"));
        assertThrows(IllegalArgumentException.class, () -> DadosDePagamento.normalizarIban("PTXX000201231234567890154"));
        assertThrows(IllegalArgumentException.class, () -> DadosDePagamento.normalizarIban("<script>"));
    }

    @Test
    void mbwayAceitaIndicativoEEspacos() {
        assertEquals("912345678", DadosDePagamento.normalizarMbway("+351 912 345 678"));
        assertEquals("962345678", DadosDePagamento.normalizarMbway("00351 96-234-5678"));
        assertEquals("932345678", DadosDePagamento.normalizarMbway("932345678"));
    }

    @Test
    void mbwayQueNaoETelemovelPortuguesERecusado() {
        for (String mau : new String[]{"212345678", "94123456", "9123456789", "+34 612345678", "abc"}) {
            assertThrows(IllegalArgumentException.class, () -> DadosDePagamento.normalizarMbway(mau), mau);
        }
    }

    @Test
    void vazioEApagar() {
        DadosDePagamento.Normalizados n = DadosDePagamento.normalizar("  ", "", null);
        assertNull(n.iban());
        assertNull(n.mbway());
        assertNull(n.nota());
    }

    @Test
    void notaDemasiadoGrandeERecusada() {
        assertThrows(IllegalArgumentException.class, () -> DadosDePagamento.normalizarNota("x".repeat(501)));
        assertEquals("Até ao fim do mês", DadosDePagamento.normalizarNota("  Até ao fim do mês \n"));
    }

    @Test
    void comoPagarEscreveSoOQueHa() {
        Liga liga = new Liga(UUID.randomUUID(), "Liga", 4, EstadoLiga.ATIVA,
                new Gestor(UUID.randomUUID(), "g@exemplo.pt", "h", "G"));
        assertNull(DadosDePagamento.comoPagar(liga));

        liga.definirPagamento(IBAN_EXEMPLO, "912345678", "Referência: nome da equipa");
        assertEquals("IBAN: PT50 0002 0123 1234 5678 9015 4\nMB Way: 912 345 678\nReferência: nome da equipa",
                DadosDePagamento.comoPagar(liga));

        liga.definirPagamento(null, "912345678", null);
        assertTrue(DadosDePagamento.comoPagar(liga).equals("MB Way: 912 345 678"));
    }
}
