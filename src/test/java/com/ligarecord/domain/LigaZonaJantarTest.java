package com.ligarecord.domain;

import com.ligarecord.domain.enums.EstadoLiga;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** A barra "Estes pagam o jantar todo": 3 por omissão, 2, ou desligada. */
class LigaZonaJantarTest {

    private Liga liga() {
        Gestor gestor = new Gestor(UUID.randomUUID(), "gestor@teste.pt", "hash", "Gestor");
        return new Liga(UUID.randomUUID(), "Liga", 10, EstadoLiga.ATIVA, gestor);
    }

    @Test
    void porOmissaoSaoTres() {
        assertEquals(3, liga().getZonaJantar());
    }

    @Test
    void aceitaDoisTresEZero() {
        Liga liga = liga();
        for (int valor : new int[] {2, 0, 3}) {
            liga.setZonaJantar(valor);
            assertEquals(valor, liga.getZonaJantar());
        }
    }

    @Test
    void recusaOResto() {
        Liga liga = liga();
        for (int valor : new int[] {1, 4, -1, 10}) {
            assertThrows(IllegalArgumentException.class, () -> liga.setZonaJantar(valor));
        }
        assertEquals(3, liga.getZonaJantar());
    }
}
