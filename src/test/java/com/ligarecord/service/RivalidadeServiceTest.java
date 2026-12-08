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

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RivalidadeServiceTest {

    private JornadaService jornadaService;
    private final RivalidadeService rivalidades = new RivalidadeService();
    private Liga liga;
    private Equipa alfa;
    private Equipa beta;
    private Equipa gama;

    @BeforeEach
    void setUp() {
        DividaService dividaService = new DividaService(new DividaRepositoryImpl(), new ClassificacaoService());
        jornadaService = new JornadaService(new JornadaRepositoryImpl(),
                new RegraDividaService(new RegraDividaRepositoryImpl()),
                new CobrancaPeriodoService(new ClassificacaoService(), dividaService), dividaService);
        liga = new Liga(UUID.randomUUID(), "Liga", 10, EstadoLiga.ATIVA,
                new Gestor(UUID.randomUUID(), "g@exemplo.pt", "x", "G"));
        alfa = equipa("Alfa");
        beta = equipa("Beta");
        gama = equipa("Gama");
    }

    private Equipa equipa(String nome) {
        Equipa e = new Equipa(UUID.randomUUID(), nome, new Treinador(UUID.randomUUID(), nome), liga, EstadoEquipa.ATIVA);
        liga.adicionarEquipa(e);
        return e;
    }

    /** Uma jornada fechada; o Gama fica sempre no meio para não haver desempates. */
    private Jornada jornada(int pontosAlfa, int pontosBeta) {
        Jornada j = jornadaService.abrirJornada(liga);
        jornadaService.inserirResultado(j, alfa, pontosAlfa);
        jornadaService.inserirResultado(j, beta, pontosBeta);
        jornadaService.inserirResultado(j, gama, 100);
        jornadaService.fecharJornada(j);
        if (j.getEstadoJ() == com.ligarecord.domain.enums.EstadoJornada.DESEMPATE) {
            jornadaService.resolverDesempate(j, List.of(alfa.getId(), beta.getId()));
        }
        return j;
    }

    @Test
    void contaVitoriasEmpatesEPontos() {
        jornada(5, 2);
        jornada(1, 9);
        jornada(4, 4);
        jornada(8, 1);

        RivalidadeService.FrenteAFrente f = rivalidades.frenteAFrente(liga, alfa, beta);

        assertEquals("Alfa", f.equipaA());
        assertEquals(4, f.jornadas());
        assertEquals(2, f.vitoriasA());
        assertEquals(1, f.vitoriasB());
        assertEquals(1, f.empates());
        assertEquals(18, f.pontosA());
        assertEquals(16, f.pontosB());
        assertEquals(new RivalidadeService.MaiorVitoria("T4", 7), f.maiorVitoriaA());
        assertEquals(new RivalidadeService.MaiorVitoria("T2", 8), f.maiorVitoriaB());
        assertEquals(new RivalidadeService.Serie("A", 1), f.serie());
        assertEquals(List.of("A", "B", "E", "A"), f.duelos().stream().map(RivalidadeService.Duelo::vencedor).toList());
    }

    @Test
    void aSerieContaOsDuelosSeguidosDoFim() {
        jornada(1, 2);
        jornada(1, 3);
        jornada(1, 4);

        assertEquals(new RivalidadeService.Serie("B", 3), rivalidades.frenteAFrente(liga, alfa, beta).serie());
        assertEquals(new RivalidadeService.Serie("A", 3), rivalidades.frenteAFrente(liga, beta, alfa).serie(),
                "trocar a ordem troca os lados");
    }

    @Test
    void umEmpateNoFimNaoTemSerie() {
        jornada(5, 1);
        jornada(3, 3);

        assertNull(rivalidades.frenteAFrente(liga, alfa, beta).serie());
    }

    @Test
    void jornadasAbertasETreinosQueNaoContamFicamDeFora() {
        liga.setPontosTreinoContam(false);
        jornada(5, 1);
        Jornada aberta = jornadaService.abrirJornada(liga);
        jornadaService.inserirResultado(aberta, alfa, 1);
        jornadaService.inserirResultado(aberta, beta, 9);

        RivalidadeService.FrenteAFrente f = rivalidades.frenteAFrente(liga, alfa, beta);
        assertEquals(0, f.jornadas());
        assertNull(f.serie());
        assertNull(f.maiorVitoriaA());
    }

    @Test
    void soContamAsJornadasEmQueAsDuasJogaram() {
        jornada(5, 1);
        Equipa nova = equipa("Nova");

        RivalidadeService.FrenteAFrente f = rivalidades.frenteAFrente(liga, alfa, nova);
        assertEquals(0, f.jornadas());
    }

    @Test
    void recusaAMesmaEquipaOuFaltaDeEquipa() {
        assertThrows(IllegalArgumentException.class, () -> rivalidades.frenteAFrente(liga, alfa, alfa));
        assertThrows(IllegalArgumentException.class, () -> rivalidades.frenteAFrente(liga, alfa, null));
    }
}
