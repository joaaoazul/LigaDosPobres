package com.ligarecord.service;

import com.ligarecord.domain.BlocoDivida;
import com.ligarecord.domain.Divida;
import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.Gestor;
import com.ligarecord.domain.Jornada;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.ResultadoJornada;
import com.ligarecord.domain.Treinador;
import com.ligarecord.domain.RegraDivida;
import com.ligarecord.domain.enums.EscalaDivida;
import com.ligarecord.domain.enums.EstadoEquipa;
import com.ligarecord.domain.enums.EstadoJornada;
import com.ligarecord.domain.enums.EstadoLiga;
import com.ligarecord.domain.enums.TipoBloco;
import com.ligarecord.repository.DividaRepositoryImpl;
import com.ligarecord.repository.JornadaRepositoryImpl;
import com.ligarecord.repository.RegraDividaRepositoryImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Corrigir uma jornada já fechada. O que importa aqui é o dinheiro: a
 * correção tem de lançar exatamente a diferença entre o que cada equipa pagou
 * por esta jornada e o que devia ter pago — nem mais, nem a equipas em que
 * ninguém tocou.
 */
class JornadaServiceCorrecaoTest {

    private JornadaService jornadaService;
    private DividaService dividaService;
    private RegraDividaService regraDividaService;
    private Liga liga;
    private Equipa primeira;
    private Equipa segunda;
    private Equipa terceira;
    private Equipa quarta;

    @BeforeEach
    void setUp() {
        regraDividaService = new RegraDividaService(new RegraDividaRepositoryImpl());
        dividaService = new DividaService(new DividaRepositoryImpl(), new ClassificacaoService());
        jornadaService = new JornadaService(new JornadaRepositoryImpl(), regraDividaService,
                new CobrancaPeriodoService(new ClassificacaoService(), dividaService), dividaService);

        Gestor gestor = new Gestor(UUID.randomUUID(), "gestor@teste.pt", "hash", "Gestor de Teste");
        liga = new Liga(UUID.randomUUID(), "Liga de Teste", 10, EstadoLiga.ATIVA, gestor);

        primeira = equipa("Primeira");
        segunda = equipa("Segunda");
        terceira = equipa("Terceira");
        quarta = equipa("Quarta");
        List.of(primeira, segunda, terceira, quarta).forEach(liga::adicionarEquipa);
    }

    private Equipa equipa(String nome) {
        return new Equipa(UUID.randomUUID(), nome, new Treinador(UUID.randomUUID(), nome + " (treinador)"),
                liga, EstadoEquipa.ATIVA);
    }

    private Jornada jogar(int p1, int p2, int p3, int p4) {
        Jornada jornada = jornadaService.abrirJornada(liga);
        jornadaService.inserirResultado(jornada, primeira, p1);
        jornadaService.inserirResultado(jornada, segunda, p2);
        jornadaService.inserirResultado(jornada, terceira, p3);
        jornadaService.inserirResultado(jornada, quarta, p4);
        return jornadaService.fecharJornada(jornada);
    }

    /** Uma equipa por escalão: 1º paga 0.00, 2º 0.50, 3º 1.00, 4º 1.50. */
    private void regra(int jornadasPorBloco) {
        regraDividaService.definir(liga, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("0.50"), 1, new BigDecimal("2.50"), jornadasPorBloco);
    }

    private ResultadoJornada resultado(Jornada jornada, Equipa equipa) {
        return jornada.getResultadoJ().stream()
                .filter(r -> r.getEquipa().equals(equipa)).findFirst().orElseThrow();
    }

    private BigDecimal total(Equipa equipa) {
        return dividaService.buscarPorEquipa(equipa).map(dividaService::calcularTotalDivida).orElse(BigDecimal.ZERO);
    }

    private List<BlocoDivida> acertos(Equipa equipa) {
        return dividaService.buscarPorEquipa(equipa).map(Divida::getBlocos).orElse(List.of()).stream()
                .filter(bloco -> bloco.getTipo() == TipoBloco.ACERTO).toList();
    }

    private static void assertValor(String esperado, BigDecimal real) {
        assertEquals(0, new BigDecimal(esperado).compareTo(real), "esperado " + esperado + ", veio " + real);
    }

    @Test
    void semRegraSoRecalculaAsPosicoesEDeixaRegisto() {
        Jornada jornada = jogar(4, 3, 2, 1);

        CorrecaoDeJornada correcao = jornadaService.corrigirJornada(jornada, Map.of(quarta.getId(), 10), null);

        assertEquals(1, resultado(jornada, quarta).getPosicao());
        assertEquals(2, resultado(jornada, primeira).getPosicao());
        assertEquals(4, resultado(jornada, terceira).getPosicao());
        assertEquals(EstadoJornada.FECHADA, jornada.getEstadoJ());
        assertTrue(correcao.acertos().isEmpty());
        assertEquals(1, jornada.getCorrecoes().size());
        assertEquals(null, jornada.getCorrecoes().get(0).getDetalheGestor());
        assertTrue(jornada.getCorrecoes().get(0).getDescricao().contains("Quarta: 1 → 10 pontos"));
        assertNotNull(jornada.getCorrigidaEm());
    }

    @Test
    void jornadaJaCobradaLancaADiferencaComoAcerto() {
        regra(1);
        Jornada jornada = jogar(4, 3, 2, 1);
        // Cobrado: 0.00, 0.50, 1.00, 1.50.
        assertValor("1.50", total(quarta));

        CorrecaoDeJornada correcao = jornadaService.corrigirJornada(jornada, Map.of(quarta.getId(), 10), null);

        // A quarta passa a primeira (paga 0.00, crédito de 1.50) e as outras
        // descem um lugar cada (mais 0.50 cada).
        assertValor("0.50", total(primeira));
        assertValor("1.00", total(segunda));
        assertValor("1.50", total(terceira));
        assertValor("0.00", total(quarta));
        assertEquals(4, correcao.acertos().size());
        assertValor("-1.50", acertos(quarta).get(0).getValor());
        // Os euros ficam na parte do registo que só o gestor vê.
        var registo = jornada.getCorrecoes().get(0);
        assertFalse(registo.getDescricao().contains("€"), registo.getDescricao());
        assertTrue(registo.getDetalheGestor().contains("Quarta -1,50 €"), registo.getDetalheGestor());
        assertEquals("Acerto da jornada 1 (treino)", acertos(quarta).get(0).getNome());
    }

    @Test
    void umCreditoFicaPendenteEAbateAoQueAEquipaJaTinhaPago() {
        regra(1);
        Jornada jornada = jogar(4, 3, 2, 1);
        dividaService.resolverDivida(quarta);
        assertValor("0.00", total(quarta));

        jornadaService.corrigirJornada(jornada, Map.of(quarta.getId(), 10), null);

        // Pagou 1.50 por uma jornada que afinal ganhou: a liga deve-lhe 1.50.
        assertValor("-1.50", total(quarta));
    }

    @Test
    void corrigirOutraVezSoLancaADiferencaEmRelacaoACorrecaoAnterior() {
        regra(1);
        Jornada jornada = jogar(4, 3, 2, 1);

        jornadaService.corrigirJornada(jornada, Map.of(quarta.getId(), 10), null);
        jornadaService.corrigirJornada(jornada, Map.of(quarta.getId(), 1), null);

        // Voltou tudo ao princípio: os dois acertos anulam-se.
        assertValor("0.00", total(primeira));
        assertValor("0.50", total(segunda));
        assertValor("1.00", total(terceira));
        assertValor("1.50", total(quarta));
        assertEquals(2, jornada.getCorrecoes().size());
    }

    @Test
    void umaJornadaAntigaTambemSeCorrige() {
        Jornada antiga = jogar(4, 3, 2, 1);
        jogar(1, 2, 3, 4);

        jornadaService.corrigirJornada(antiga, Map.of(primeira.getId(), 0), null);

        assertEquals(4, resultado(antiga, primeira).getPosicao());
    }

    @Test
    void jornadaFechadaAindaSemBlocoNaoLancaAcertosMasOBlocoJaLeAsPosicoesNovas() {
        regra(2);
        Jornada jornada = jogar(4, 3, 2, 1);

        CorrecaoDeJornada correcao = jornadaService.corrigirJornada(jornada, Map.of(quarta.getId(), 10), null);
        assertTrue(correcao.acertos().isEmpty());
        assertTrue(acertos(quarta).isEmpty());

        jogar(4, 3, 2, 1);

        // Quarta: 1º na primeira (0.00) e 4º na segunda (1.50).
        assertValor("1.50", total(quarta));
        // Primeira: 2º (0.50) e 1º (0.00).
        assertValor("0.50", total(primeira));
    }

    @Test
    void umaDesistenciaPosteriorNaoGeraAcertosAQuemNinguemTocou() {
        regra(1);
        Jornada jornada = jogar(4, 3, 2, 1);
        terceira.setEstado(EstadoEquipa.DESISTENTE);

        // A primeira continua em primeiro, só com mais pontos.
        CorrecaoDeJornada correcao = jornadaService.corrigirJornada(jornada, Map.of(primeira.getId(), 5), null);

        assertTrue(correcao.acertos().isEmpty());
        assertValor("1.50", total(quarta));
    }

    @Test
    void empateNovoExigeAOrdem() {
        Jornada jornada = jogar(4, 3, 2, 1);

        assertThrows(IllegalArgumentException.class,
                () -> jornadaService.corrigirJornada(jornada, Map.of(quarta.getId(), 4), null));
        // Nada mudou com o pedido recusado.
        assertEquals(1, resultado(jornada, quarta).getPontuacao());
        assertTrue(jornada.getCorrecoes().isEmpty());
    }

    @Test
    void empateNovoComOrdemFicaDesfeito() {
        regra(1);
        Jornada jornada = jogar(4, 3, 2, 1);

        jornadaService.corrigirJornada(jornada, Map.of(quarta.getId(), 4),
                List.of(quarta.getId(), primeira.getId()));

        assertEquals(1, resultado(jornada, quarta).getPosicao());
        assertEquals(2, resultado(jornada, primeira).getPosicao());
        assertTrue(resultado(jornada, quarta).isDesempateManual());
        assertFalse(resultado(jornada, segunda).isDesempateManual());
        assertValor("0.50", total(primeira));
    }

    @Test
    void ordemComEquipasQueNaoEstaoEmpatadasERecusada() {
        Jornada jornada = jogar(4, 3, 2, 1);

        assertThrows(IllegalArgumentException.class, () -> jornadaService.corrigirJornada(jornada,
                Map.of(quarta.getId(), 4), List.of(quarta.getId(), primeira.getId(), segunda.getId())));
        assertThrows(IllegalArgumentException.class, () -> jornadaService.corrigirJornada(jornada,
                Map.of(quarta.getId(), 0), List.of(quarta.getId())));
    }

    @Test
    void recusaOQueNaoFazSentido() {
        Jornada aberta = jornadaService.abrirJornada(liga);
        jornadaService.inserirResultado(aberta, primeira, 4);
        assertThrows(IllegalStateException.class,
                () -> jornadaService.corrigirJornada(aberta, Map.of(primeira.getId(), 5), null));
        jornadaService.inserirResultado(aberta, segunda, 3);
        jornadaService.inserirResultado(aberta, terceira, 2);
        jornadaService.inserirResultado(aberta, quarta, 1);
        Jornada fechada = jornadaService.fecharJornada(aberta);

        // As mesmas pontuações.
        assertThrows(IllegalArgumentException.class,
                () -> jornadaService.corrigirJornada(fechada, Map.of(primeira.getId(), 4), null));
        // Uma equipa sem resultado nesta jornada.
        assertThrows(IllegalArgumentException.class,
                () -> jornadaService.corrigirJornada(fechada, Map.of(UUID.randomUUID(), 4), null));
        // Pontuação negativa.
        assertThrows(IllegalArgumentException.class,
                () -> jornadaService.corrigirJornada(fechada, Map.of(primeira.getId(), -1), null));
        // Nada para corrigir.
        assertThrows(IllegalArgumentException.class,
                () -> jornadaService.corrigirJornada(fechada, Map.of(), null));
        // Liga terminada.
        liga.setEstado(EstadoLiga.DESATIVADA);
        assertThrows(IllegalStateException.class,
                () -> jornadaService.corrigirJornada(fechada, Map.of(primeira.getId(), 9), null));
    }

    @Test
    void avisaQuandoUmaCobrancaDeEpocaJaFeitaContavaComEstaJornada() {
        regraDividaService.definir(liga, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 1,
                BigDecimal.ZERO, 1, EscalaDivida.FORMULA, null, true,
                List.of(new RegraDivida.CobrancaPedida("Inverno", 1,
                        EscalaColada.ler("1-0€\n2-1€\n3-2€\n4-3€"))), null);
        Jornada primeiraDeTreino = jogar(4, 3, 2, 1);
        for (int i = 0; i < 4; i++) {
            jogar(4, 3, 2, 1);
        }
        jogar(4, 3, 2, 1); // 1ª oficial: dispara o Inverno

        CorrecaoDeJornada correcao = jornadaService.corrigirJornada(primeiraDeTreino,
                Map.of(quarta.getId(), 10), null);

        assertEquals(1, correcao.avisos().size());
        assertTrue(correcao.avisos().get(0).contains("Inverno"));
    }
}
