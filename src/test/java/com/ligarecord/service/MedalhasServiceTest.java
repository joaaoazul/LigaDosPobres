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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MedalhasServiceTest {

    private JornadaService jornadaService;
    private MedalhasService medalhas;
    private Liga liga;
    private final List<Equipa> equipas = new ArrayList<>();

    @BeforeEach
    void setUp() {
        DividaService dividaService = new DividaService(new DividaRepositoryImpl(), new ClassificacaoService());
        jornadaService = new JornadaService(new JornadaRepositoryImpl(),
                new RegraDividaService(new RegraDividaRepositoryImpl()),
                new CobrancaPeriodoService(new ClassificacaoService(), dividaService), dividaService);
        medalhas = new MedalhasService(new ClassificacaoService());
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
    private void jornada(int... pontos) {
        Jornada jornada = jornadaService.abrirJornada(liga);
        for (int i = 0; i < pontos.length; i++) {
            jornadaService.inserirResultado(jornada, equipas.get(i), pontos[i]);
        }
        jornadaService.fecharJornada(jornada);
    }

    private MedalhasService.Medalha medalha(String equipa, String codigo) {
        Equipa e = equipas.stream().filter(x -> x.getNome().equals(equipa)).findFirst().orElseThrow();
        return medalhas.daEquipa(liga, e).stream().filter(m -> m.codigo().equals(codigo)).findFirst().orElseThrow();
    }

    /** Três jornadas iguais, uma em que o F dispara, e mais uma igual. */
    private void epocaDoFoguete() {
        jornada(6, 5, 4, 3, 2, 1);
        jornada(6, 5, 4, 3, 2, 1);
        jornada(6, 5, 4, 3, 2, 1);
        jornada(6, 5, 4, 3, 2, 30);
        jornada(6, 5, 4, 3, 2, 1);
    }

    @Test
    void semJornadasNinguemTemMedalhas() {
        List<MedalhasService.Medalha> todas = medalhas.daEquipa(liga, equipas.getFirst());
        assertEquals(9, todas.size());
        assertTrue(todas.stream().noneMatch(MedalhasService.Medalha::conquistada));
        assertTrue(todas.stream().allMatch(m -> m.detalhe() == null));
    }

    @Test
    void vencerJornadasEEmSerie() {
        epocaDoFoguete();

        assertTrue(medalha("A", "vencedor").conquistada());
        assertEquals("4 jornadas ganhas", medalha("A", "vencedor").detalhe());
        assertEquals("Até à T3", medalha("A", "serie").detalhe());
        assertEquals("Na T4", medalha("F", "vencedor").detalhe());
        assertFalse(medalha("F", "serie").conquistada());
        assertFalse(medalha("B", "vencedor").conquistada());
    }

    @Test
    void sempreNoPodio() {
        epocaDoFoguete();

        assertEquals("Até à T5", medalha("A", "podio").detalhe(), "o 2.º da jornada 4 não quebra a série");
        assertTrue(medalha("C", "podio").conquistada() == false, "o C caiu para 4.º na T4");
    }

    @Test
    void recordeFogueteLiderEFugaAoJantar() {
        epocaDoFoguete();

        assertEquals("30 pontos na T4", medalha("F", "recorde").detalhe());
        assertFalse(medalha("A", "recorde").conquistada());
        assertEquals("Do 6.º ao 1.º na T4", medalha("F", "foguete").detalhe());
        assertEquals("Desde a T4", medalha("F", "lider").detalhe());
        assertEquals("Desde a T1", medalha("A", "lider").detalhe());
        assertEquals("Saiu na T4", medalha("F", "fuga").detalhe());
        assertFalse(medalha("E", "fuga").conquistada(), "o E nunca saiu da zona");
    }

    @Test
    void semZonaDoJantarNaoHaFuga() {
        liga.setZonaJantar(0);
        epocaDoFoguete();

        assertFalse(medalha("F", "fuga").conquistada());
    }

    @Test
    void colherDePauEDaVergonha() {
        epocaDoFoguete();

        MedalhasService.Medalha colher = medalha("F", "colher");
        assertTrue(colher.conquistada());
        assertTrue(colher.daVergonha());
        assertEquals("Na T1", colher.detalhe());
        assertEquals("Na T4", medalha("E", "colher").detalhe());
        assertFalse(medalha("A", "colher").conquistada());
    }

    @Test
    void acimaDaMediaCincoSeguidas() {
        for (int i = 0; i < 5; i++) {
            jornada(9, 5, 4, 3, 2, 1);
        }

        assertEquals("Até à T5", medalha("A", "regular").detalhe());
        assertTrue(medalha("B", "regular").conquistada(), "5 contra a média de 4");
        assertFalse(medalha("C", "regular").conquistada());
    }

    @Test
    void treinosQueNaoContamNaoDaoMedalhas() {
        liga.setPontosTreinoContam(false);
        jornada(1, 2, 3, 4, 5, 6);

        boolean treino = liga.getJornadas().getFirst().iseTreino();
        assertEquals(!treino, medalha("F", "vencedor").conquistada(),
                "só conta se a jornada contar para a tabela");
    }
}
