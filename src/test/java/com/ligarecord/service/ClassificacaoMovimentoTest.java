package com.ligarecord.service;

import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.Gestor;
import com.ligarecord.domain.Jornada;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.Treinador;
import com.ligarecord.domain.enums.EstadoEquipa;
import com.ligarecord.domain.enums.EstadoLiga;
import com.ligarecord.repository.DividaRepositoryImpl;
import com.ligarecord.repository.JornadaRepositoryImpl;
import com.ligarecord.repository.RegraDividaRepositoryImpl;
import com.ligarecord.service.ClassificacaoService.Movimento;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A seta da classificação e a coluna "Última": o que a última jornada fechada
 * fez a cada equipa.
 */
class ClassificacaoMovimentoTest {

    private final ClassificacaoService classificacaoService = new ClassificacaoService();
    private JornadaService jornadaService;
    private Liga liga;
    private Equipa alfa;
    private Equipa beta;
    private Equipa gama;

    @BeforeEach
    void setUp() {
        DividaService dividaService = new DividaService(new DividaRepositoryImpl(), new ClassificacaoService());
        jornadaService = new JornadaService(new JornadaRepositoryImpl(),
                new RegraDividaService(new RegraDividaRepositoryImpl()),
                new CobrancaPeriodoService(new ClassificacaoService(), dividaService),
                dividaService);
        Gestor gestor = new Gestor(UUID.randomUUID(), "gestor@teste.pt", "hash", "Gestor");
        liga = new Liga(UUID.randomUUID(), "Teste", 10, EstadoLiga.ATIVA, gestor);
        alfa = equipa("Alfa");
        beta = equipa("Beta");
        gama = equipa("Gama");
    }

    private Equipa equipa(String nome) {
        Equipa equipa = new Equipa(UUID.randomUUID(), nome, new Treinador(UUID.randomUUID(), nome), liga,
                EstadoEquipa.ATIVA);
        liga.adicionarEquipa(equipa);
        return equipa;
    }

    private Jornada jornada(int pontosAlfa, int pontosBeta, int pontosGama, boolean fechar) {
        Jornada jornada = jornadaService.abrirJornada(liga);
        jornadaService.inserirResultado(jornada, alfa, pontosAlfa);
        jornadaService.inserirResultado(jornada, beta, pontosBeta);
        jornadaService.inserirResultado(jornada, gama, pontosGama);
        if (fechar) {
            jornadaService.fecharJornada(jornada);
        }
        return jornada;
    }

    @Test
    void semJornadaFechadaNaoHaMovimento() {
        assertTrue(classificacaoService.movimentoDaUltimaJornada(liga).isEmpty());
        jornada(10, 5, 1, false);
        assertTrue(classificacaoService.movimentoDaUltimaJornada(liga).isEmpty(),
                "uma jornada aberta não conta");
    }

    @Test
    void naPrimeiraJornadaHaPontosMasNaoHaSeta() {
        jornada(10, 5, 1, true);

        Map<UUID, Movimento> m = classificacaoService.movimentoDaUltimaJornada(liga);

        assertEquals(10, m.get(alfa.getId()).ultima());
        assertEquals(1, m.get(gama.getId()).ultima());
        assertNull(m.get(alfa.getId()).variacao());
    }

    /**
     * Antes: Alfa 10, Beta 5, Gama 1. A segunda jornada dá 20 à Gama, que
     * passa de 3.º a 1.º; Alfa e Beta descem um lugar cada.
     */
    @Test
    void contaOsLugaresGanhosEPerdidosNaUltimaJornada() {
        jornada(10, 5, 1, true);
        jornada(1, 0, 20, true);

        Map<UUID, Movimento> m = classificacaoService.movimentoDaUltimaJornada(liga);

        assertEquals(new Movimento(20, 2), m.get(gama.getId()));
        assertEquals(new Movimento(1, -1), m.get(alfa.getId()));
        assertEquals(new Movimento(0, -1), m.get(beta.getId()));
    }

    /** Pontuações a meio de serem lançadas não mexem na seta nem na "Última". */
    @Test
    void aJornadaAbertaNaoMexeNaSeta() {
        jornada(10, 5, 1, true);
        jornada(1, 0, 20, true);
        jornada(0, 100, 0, false);

        Map<UUID, Movimento> m = classificacaoService.movimentoDaUltimaJornada(liga);

        assertEquals(new Movimento(0, -1), m.get(beta.getId()));
    }

    @Test
    void desistenteNaoTemSeta() {
        jornada(10, 5, 1, true);
        jornada(1, 0, 20, true);
        beta.setEstado(EstadoEquipa.DESISTENTE);

        Map<UUID, Movimento> m = classificacaoService.movimentoDaUltimaJornada(liga);

        assertNull(m.get(beta.getId()).variacao());
        assertEquals(0, m.get(beta.getId()).ultima());
    }

    /** Numa liga onde o treino não conta, as jornadas de treino também não fazem seta. */
    @Test
    void jornadasDeTreinoQueNaoContamFicamDeFora() {
        jornada(10, 5, 1, true);
        liga.setPontosTreinoContam(false);

        assertTrue(classificacaoService.movimentoDaUltimaJornada(liga).isEmpty());
    }
}
