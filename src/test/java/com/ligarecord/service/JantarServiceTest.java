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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JantarServiceTest {

    private JornadaService jornadaService;
    private JantarService jantar;
    private Liga liga;
    private final List<Equipa> equipas = new ArrayList<>();

    @BeforeEach
    void setUp() {
        DividaService dividaService = new DividaService(new DividaRepositoryImpl(), new ClassificacaoService());
        jornadaService = new JornadaService(new JornadaRepositoryImpl(),
                new RegraDividaService(new RegraDividaRepositoryImpl()),
                new CobrancaPeriodoService(new ClassificacaoService(), dividaService), dividaService);
        jantar = new JantarService(new ClassificacaoService());
        liga = new Liga(UUID.randomUUID(), "Liga", 10, EstadoLiga.ATIVA,
                new Gestor(UUID.randomUUID(), "g@exemplo.pt", "x", "G"));
        for (String nome : List.of("A", "B", "C", "D", "E", "F")) {
            Equipa equipa = new Equipa(UUID.randomUUID(), nome, new Treinador(UUID.randomUUID(), nome), liga,
                    EstadoEquipa.ATIVA);
            liga.adicionarEquipa(equipa);
            equipas.add(equipa);
        }
    }

    /** Fecha uma jornada com estes pontos, pela ordem A a F. */
    private Jornada jornada(int... pontos) {
        Jornada jornada = jornadaService.abrirJornada(liga);
        for (int i = 0; i < pontos.length; i++) {
            jornadaService.inserirResultado(jornada, equipas.get(i), pontos[i]);
        }
        jornadaService.fecharJornada(jornada);
        return jornada;
    }

    private JantarService.EquipaNoJantar daEquipa(JantarService.Previsao previsao, String nome) {
        return previsao.equipas().stream().filter(e -> e.equipa().equals(nome)).findFirst().orElseThrow();
    }

    @Test
    void semOTotalDaEpocaHaZonaMasNaoHaContasNemProbabilidade() {
        jornada(6, 5, 4, 3, 2, 1);
        JantarService.Previsao previsao = jantar.previsao(liga);
        assertEquals(3, previsao.zona());
        assertNull(previsao.jornadasQueFaltam());
        assertTrue(daEquipa(previsao, "F").naZona());
        assertNull(daEquipa(previsao, "F").probabilidade());
        assertNull(daEquipa(previsao, "F").contas());
    }

    @Test
    void comPoucasEquipasNaoHaZona() {
        liga.getEquipas().get(5).setEstado(EstadoEquipa.DESISTENTE);
        liga.setJornadasOficiais(10);
        JantarService.Previsao previsao = jantar.previsao(liga);
        assertEquals(0, previsao.zona(), "5 ativas não chegam para pódio e zona de 3");
        assertTrue(previsao.equipas().isEmpty());
    }

    @Test
    void faltamAsOficiaisEOsTreinosQueContam() {
        liga.setJornadasOficiais(10);
        jornada(6, 5, 4, 3, 2, 1);
        jornada(6, 5, 4, 3, 2, 1);
        // Treinos contam por omissão: faltam 3 treinos + 10 oficiais.
        assertEquals(13, jantar.previsao(liga).jornadasQueFaltam());
        liga.setPontosTreinoContam(false);
        assertEquals(10, jantar.previsao(liga).jornadasQueFaltam());
    }

    @Test
    void quemVaiMuitoAtrasQuaseCertoPagaEOLiderQuaseNunca() {
        liga.setJornadasOficiais(1);
        for (int i = 0; i < 5; i++) {
            jornada(60, 50, 40, 30, 20, 10);
        }
        Jornada oficial = jornada(60, 50, 40, 30, 20, 10);
        assertTrue(!oficial.iseTreino());
        // Fechada a única oficial, a época acabou: é o veredicto.
        JantarService.Previsao fim = jantar.previsao(liga);
        assertEquals(0, fim.jornadasQueFaltam());
        assertEquals(100.0, daEquipa(fim, "F").probabilidade());
        assertEquals(0.0, daEquipa(fim, "A").probabilidade());
        assertEquals("Época acabada: paga o jantar.", daEquipa(fim, "F").contas());

        liga.setJornadasOficiais(5);
        JantarService.Previsao meio = jantar.previsao(liga);
        assertEquals(4, meio.jornadasQueFaltam());
        assertTrue(daEquipa(meio, "F").probabilidade() > 95, "F: " + daEquipa(meio, "F").probabilidade());
        assertTrue(daEquipa(meio, "A").probabilidade() < 1, "A: " + daEquipa(meio, "A").probabilidade());
        double soma = meio.equipas().stream().mapToDouble(JantarService.EquipaNoJantar::probabilidade).sum();
        assertEquals(300.0, soma, 0.5, "três lugares na zona em cada simulação");
    }

    @Test
    void aProbabilidadeNaoMudaDeVisitaParaVisita() {
        liga.setJornadasOficiais(20);
        jornada(6, 5, 4, 3, 2, 1);
        jornada(1, 2, 3, 4, 5, 6);
        assertEquals(jantar.previsao(liga), jantar.previsao(liga));
    }

    @Test
    void asContasDaSalvacao() {
        liga.setJornadasOficiais(10);
        liga.setPontosTreinoContam(false);
        for (int i = 0; i < 5; i++) {
            jornada(6, 5, 4, 3, 2, 1);
        }
        jornada(30, 25, 20, 12, 10, 5);
        JantarService.Previsao previsao = jantar.previsao(liga);
        assertEquals(9, previsao.jornadasQueFaltam());
        // C tem 20, D (o primeiro da zona) tem 12: 8 de folga.
        assertEquals("8 pontos de folga para a zona do jantar (D), com 9 jornadas por jogar.",
                daEquipa(previsao, "C").contas());
        // F tem 5, C (o último fora) tem 20: tem de recuperar 16, 2 por jornada.
        assertEquals("Para sair da zona tem de recuperar 16 pontos a C nas 9 jornadas que faltam (2 por jornada).",
                daEquipa(previsao, "F").contas());
    }

    @Test
    void quemEntraESaiDaZonaComAJornada() {
        jornada(6, 5, 4, 3, 2, 1);
        Jornada segunda = jornada(1, 2, 3, 6, 5, 4);
        // Depois da 1.ª: D, E, F na zona (3, 2, 1). Depois da 2.ª: A 7, B 7, C 7, D 9, E 7, F 5:
        // D sai; entre os 7 o nome decide, por isso C e E ficam com F na zona.
        Map<UUID, Integer> mudancas = jantar.mudancasDeZona(liga, segunda);
        assertEquals(-1, mudancas.get(equipas.get(3).getId()), "D saiu");
        assertEquals(1, mudancas.get(equipas.get(2).getId()), "C entrou");
        assertNull(mudancas.get(equipas.get(5).getId()), "F continua");
        assertNull(mudancas.get(equipas.get(4).getId()), "E continua");
    }

    @Test
    void naPrimeiraJornadaNinguemEntraNemSai() {
        Jornada primeira = jornada(6, 5, 4, 3, 2, 1);
        assertTrue(jantar.mudancasDeZona(liga, primeira).isEmpty());
    }
}
