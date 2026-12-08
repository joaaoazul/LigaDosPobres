package com.ligarecord.service;

import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.Gestor;
import com.ligarecord.domain.Jornada;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.Treinador;
import com.ligarecord.domain.enums.EstadoEquipa;
import com.ligarecord.domain.enums.EstadoLiga;
import com.ligarecord.repository.BocaRepositoryImpl;
import com.ligarecord.repository.DividaRepositoryImpl;
import com.ligarecord.repository.JornadaRepositoryImpl;
import com.ligarecord.repository.RegraDividaRepositoryImpl;
import com.ligarecord.web.PedidosDemaisException;
import com.ligarecord.web.RecursoNaoEncontradoException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BocasServiceTest {

    /** Um relógio que se pode adiantar. */
    static class Relogio extends Clock {
        Instant agora = Instant.parse("2026-12-08T20:00:00Z");

        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zona) { return this; }
        @Override public Instant instant() { return agora; }
    }

    private final Relogio relogio = new Relogio();
    private final BocasService bocas = new BocasService(new BocaRepositoryImpl(), relogio);
    private JornadaService jornadaService;
    private Liga liga;
    private Gestor gestor;
    private Gestor marco;
    private Gestor rita;
    private Gestor estranho;
    private Jornada fechada;

    @BeforeEach
    void setUp() {
        DividaService dividaService = new DividaService(new DividaRepositoryImpl(), new ClassificacaoService());
        jornadaService = new JornadaService(new JornadaRepositoryImpl(),
                new RegraDividaService(new RegraDividaRepositoryImpl()),
                new CobrancaPeriodoService(new ClassificacaoService(), dividaService), dividaService);
        gestor = conta("Marta");
        marco = conta("Marco");
        rita = conta("Rita");
        estranho = conta("Estranho");
        liga = new Liga(UUID.randomUUID(), "Liga", 10, EstadoLiga.ATIVA, gestor);
        Equipa bairro = equipa("Bairro FC", marco);
        Equipa sofa = equipa("Real Sofá", rita);
        fechada = jornadaService.abrirJornada(liga);
        jornadaService.inserirResultado(fechada, bairro, 5);
        jornadaService.inserirResultado(fechada, sofa, 3);
        jornadaService.fecharJornada(fechada);
    }

    private static Gestor conta(String nome) {
        return new Gestor(UUID.randomUUID(), nome.toLowerCase() + "@exemplo.pt", "x", nome);
    }

    private Equipa equipa(String nome, Gestor conta) {
        Treinador t = new Treinador(UUID.randomUUID(), "T " + nome);
        t.setConta(conta);
        Equipa e = new Equipa(UUID.randomUUID(), nome, t, liga, EstadoEquipa.ATIVA);
        liga.adicionarEquipa(e);
        return e;
    }

    @Test
    void escreveELeComPapelEDono() {
        bocas.escrever(liga, fechada.getId(), marco, "  Para a semana há mais.  ");
        bocas.escrever(liga, fechada.getId(), gestor, "Calma, rapazes.");

        BocasService.Conversa vista = bocas.conversa(liga, fechada.getId(), rita);
        assertTrue(vista.podeEscrever());
        assertEquals(2, vista.bocas().size());
        BocasService.BocaVista primeira = vista.bocas().getFirst();
        assertEquals("Marco", primeira.autor());
        assertEquals("Bairro FC", primeira.papel());
        assertEquals("Para a semana há mais.", primeira.texto());
        assertFalse(primeira.minha());
        assertFalse(primeira.podeApagar());
        assertEquals("Gestor", vista.bocas().get(1).papel());

        assertTrue(bocas.conversa(liga, fechada.getId(), gestor).bocas().getFirst().podeApagar(),
                "o gestor pode apagar a de qualquer um");
    }

    @Test
    void quemNaoEstaNaLigaNaoVeNemEscreve() {
        assertThrows(RecursoNaoEncontradoException.class, () -> bocas.conversa(liga, fechada.getId(), estranho));
        assertThrows(RecursoNaoEncontradoException.class,
                () -> bocas.escrever(liga, fechada.getId(), estranho, "olá"));
    }

    @Test
    void soEmJornadasFechadas() {
        Jornada aberta = jornadaService.abrirJornada(liga);
        assertThrows(IllegalStateException.class, () -> bocas.escrever(liga, aberta.getId(), marco, "já ganhei"));
        assertThrows(IllegalStateException.class, () -> bocas.conversa(liga, aberta.getId(), marco));
        assertThrows(RecursoNaoEncontradoException.class,
                () -> bocas.conversa(liga, UUID.randomUUID(), marco));
    }

    @Test
    void numaLigaTerminadaFicamParaLer() {
        bocas.escrever(liga, fechada.getId(), marco, "Fim.");
        UUID id = bocas.conversa(liga, fechada.getId(), marco).bocas().getFirst().id();
        liga.setEstado(EstadoLiga.DESATIVADA);

        BocasService.Conversa vista = bocas.conversa(liga, fechada.getId(), marco);
        assertFalse(vista.podeEscrever());
        assertEquals(1, vista.bocas().size());
        assertThrows(IllegalStateException.class, () -> bocas.escrever(liga, fechada.getId(), marco, "mais"));
        assertThrows(IllegalStateException.class, () -> bocas.reagir(liga, id, rita, "riso"));
    }

    @Test
    void apagaQuemEscreveuOuOGestor() {
        UUID daRita = bocas.escrever(liga, fechada.getId(), rita, "Sorte.").id();
        UUID doMarco = bocas.escrever(liga, fechada.getId(), marco, "Talento.").id();

        assertThrows(IllegalArgumentException.class, () -> bocas.apagar(liga, daRita, marco));
        bocas.apagar(liga, daRita, rita);
        bocas.apagar(liga, doMarco, gestor);

        assertTrue(bocas.conversa(liga, fechada.getId(), marco).bocas().isEmpty());
    }

    @Test
    void reagirLigaEDesliga() {
        UUID id = bocas.escrever(liga, fechada.getId(), marco, "Quem é o maior?").id();

        bocas.reagir(liga, id, rita, "palhaco");
        List<BocasService.Reacao> depois = bocas.reagir(liga, id, gestor, "palhaco");
        assertEquals(List.of(new BocasService.Reacao("palhaco", 2, true)), depois);

        assertEquals(List.of(new BocasService.Reacao("palhaco", 1, false)), bocas.reagir(liga, id, gestor, "palhaco"));
        assertThrows(IllegalArgumentException.class, () -> bocas.reagir(liga, id, rita, "bomba"));

        BocasService.BocaVista vista = bocas.conversa(liga, fechada.getId(), rita).bocas().getFirst();
        assertEquals(List.of(new BocasService.Reacao("palhaco", 1, true)), vista.reacoes());
    }

    @Test
    void umaBocaDeOutraLigaNaoSeEncontra() {
        UUID id = bocas.escrever(liga, fechada.getId(), marco, "Aqui.").id();
        Liga outra = new Liga(UUID.randomUUID(), "Outra", 10, EstadoLiga.ATIVA, marco);

        assertThrows(RecursoNaoEncontradoException.class, () -> bocas.apagar(outra, id, marco));
        assertThrows(RecursoNaoEncontradoException.class, () -> bocas.reagir(outra, id, marco, "riso"));
    }

    @Test
    void limiteDeBocasPorHora() {
        for (int i = 0; i < BocasService.BOCAS_POR_HORA; i++) {
            bocas.escrever(liga, fechada.getId(), marco, "boca " + i);
        }
        assertThrows(PedidosDemaisException.class, () -> bocas.escrever(liga, fechada.getId(), marco, "mais uma"));
        bocas.escrever(liga, fechada.getId(), rita, "a Rita ainda pode");

        relogio.agora = relogio.agora.plus(Duration.ofMinutes(61));
        bocas.escrever(liga, fechada.getId(), marco, "uma hora depois já dá");
    }

    @Test
    void limpaOTexto() {
        assertEquals("a\n\nb", BocasService.limpar("  a\r\n\n\n\n\nb\u0007 "));
        assertEquals("olá", BocasService.limpar("o‮lá"));
        assertEquals("👨‍👩‍👧", BocasService.limpar("👨‍👩‍👧"), "a junção dos emojis fica");
        assertThrows(IllegalArgumentException.class, () -> BocasService.limpar("   \n "));
        assertThrows(IllegalArgumentException.class, () -> BocasService.limpar(null));
        assertEquals(280, BocasService.limpar("😀".repeat(280)).codePointCount(0, 560), "um emoji conta um");
        assertThrows(IllegalArgumentException.class, () -> BocasService.limpar("x".repeat(281)));
    }
}
