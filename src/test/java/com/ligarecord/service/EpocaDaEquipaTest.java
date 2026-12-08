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
import com.ligarecord.service.ClassificacaoService.JornadaDaEquipa;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A época de uma equipa jornada a jornada, para a página de estatísticas.
 */
class EpocaDaEquipaTest {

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
    void semJornadasFechadasAEpocaVemVazia() {
        jornada(10, 5, 1, false);
        assertTrue(classificacaoService.epocaDaEquipa(liga, gama).isEmpty(), "a aberta não entra");
    }

    @Test
    void cadaJornadaTrazPontosMediaLugarEGeral() {
        jornada(10, 5, 1, true);
        jornada(1, 0, 20, true);
        jornada(0, 0, 500, false);

        List<JornadaDaEquipa> epoca = classificacaoService.epocaDaEquipa(liga, gama);

        assertEquals(2, epoca.size(), "só as fechadas");
        JornadaDaEquipa primeira = epoca.get(0);
        JornadaDaEquipa segunda = epoca.get(1);
        assertEquals(1, primeira.pontos());
        assertEquals(5.3, primeira.mediaDaLiga());
        assertEquals(3, primeira.lugar());
        assertEquals(3, primeira.geral());
        assertEquals(3, primeira.equipasNaJornada());
        assertEquals(20, segunda.pontos());
        assertEquals(7.0, segunda.mediaDaLiga());
        assertEquals(1, segunda.lugar());
        assertEquals(1, segunda.geral(), "21 pontos contra 11 e 5");
        assertTrue(primeira.numero() < segunda.numero() || primeira.treino() != segunda.treino(),
                "por ordem cronológica");
    }

    @Test
    void equipaQueNaoJogouVemSemPontosMasComGeral() {
        jornada(10, 5, 1, true);
        Equipa delta = equipa("Delta");
        jornada(1, 2, 3, true);

        List<JornadaDaEquipa> epoca = classificacaoService.epocaDaEquipa(liga, delta);

        assertEquals(2, epoca.size());
        assertNull(epoca.get(0).pontos());
        assertNull(epoca.get(0).lugar());
        assertEquals(4, epoca.get(0).geral(), "entrou depois, está em último com 0");
        assertNull(epoca.get(1).pontos(), "não tem resultado na segunda");
    }
}
