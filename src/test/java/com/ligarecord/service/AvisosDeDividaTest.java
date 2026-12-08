package com.ligarecord.service;

import com.ligarecord.domain.BlocoDivida;
import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.Gestor;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.Treinador;
import com.ligarecord.domain.enums.EstadoEquipa;
import com.ligarecord.domain.enums.EstadoLiga;
import com.ligarecord.email.EnviadorDeEmail;
import com.ligarecord.repository.DividaRepositoryImpl;
import com.ligarecord.repository.LigaRepositoryImpl;
import com.ligarecord.web.PedidosDemaisException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Os avisos por email, sem Spring: os eventos que o {@link DividaService}
 * publica são apanhados numa lista e entregues à mão, como o Spring faria
 * depois do commit.
 */
class AvisosDeDividaTest {

    /** Um email que "saiu". */
    record Enviado(String para, String assunto, String texto, String html) {
    }

    private final List<Object> eventos = new ArrayList<>();
    private final List<Enviado> enviados = new ArrayList<>();
    private final List<Long> esperas = new ArrayList<>();
    private Instant agora = Instant.parse("2026-12-08T10:00:00Z");

    private DividaRepositoryImpl dividaRepository;
    private LigaRepositoryImpl ligaRepository;
    private DividaService dividaService;
    private AvisosDeDivida avisos;
    private Liga liga;
    private Equipa alfa;
    private Equipa beta;
    private Gestor contaAlfa;

    @BeforeEach
    void setUp() {
        dividaRepository = new DividaRepositoryImpl();
        ligaRepository = new LigaRepositoryImpl();
        dividaService = new DividaService(dividaRepository, new ClassificacaoService(), eventos::add);
        EnviadorDeEmail email = (para, assunto, texto, html, responderA) -> {
            enviados.add(new Enviado(para, assunto, texto, html));
            return true;
        };
        Clock relogio = new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return agora;
            }
        };
        avisos = new AvisosDeDivida(dividaRepository, ligaRepository, email,
                new LinksDaAplicacao("https://quota.exemplo.pt"), TransactionOperations.withoutTransaction(),
                eventos::add, relogio, esperas::add);

        Gestor dono = confirmada(new Gestor(UUID.randomUUID(), "gestora@exemplo.pt", "hash", "Marta Gestora"));
        liga = new Liga(UUID.randomUUID(), "Liga do Bairro", 10, EstadoLiga.ATIVA, dono);
        liga.setAvisosEmail(true);
        ligaRepository.guardarLiga(liga);

        contaAlfa = confirmada(new Gestor(UUID.randomUUID(), "rui@exemplo.pt", "hash", "Rui Treinador"));
        alfa = equipa("Alfa", contaAlfa);
        beta = equipa("Beta", null);
    }

    /** Os avisos só vão para emails confirmados; as contas destes testes já o estão. */
    private static Gestor confirmada(Gestor conta) {
        conta.marcarEmailVerificado();
        return conta;
    }

    private Equipa equipa(String nome, Gestor conta) {
        Treinador treinador = new Treinador(UUID.randomUUID(), "Treinador " + nome);
        treinador.setEmail(nome.toLowerCase() + "@convite.exemplo.pt");
        treinador.setConta(conta);
        Equipa equipa = new Equipa(UUID.randomUUID(), nome, treinador, liga, EstadoEquipa.ATIVA);
        liga.adicionarEquipa(equipa);
        return equipa;
    }

    /** O que o Spring faz depois do commit: entrega cada evento ao seu ouvinte. */
    private void depoisDoCommit() {
        List<Object> pendentes = new ArrayList<>(eventos);
        eventos.clear();
        for (Object evento : pendentes) {
            if (evento instanceof BlocoLancado bloco) {
                avisos.aoLancarBloco(bloco);
            } else if (evento instanceof PagamentoAvisado pagamento) {
                avisos.aoAvisarPagamento(pagamento);
            } else if (evento instanceof AvisosDeDivida.LembretesPedidos lembretes) {
                avisos.aoPedirLembretes(lembretes);
            }
        }
    }

    // ------------------------------------------------------------- blocos ---

    @Test
    void blocoNovoAvisaOTreinadorNoEmailDaContaComOTotal() {
        dividaService.registarBloco(alfa, new BigDecimal("1.50"));
        dividaService.registarBloco(alfa, new BigDecimal("2.00"));
        depoisDoCommit();

        assertEquals(2, enviados.size());
        Enviado ultimo = enviados.get(1);
        // A conta, e não o email que o gestor escreveu no convite.
        assertEquals("rui@exemplo.pt", ultimo.para());
        assertEquals("Liga do Bairro: Alfa deve 3,50 €", ultimo.assunto());
        assertTrue(ultimo.texto().contains("Bloco 2, 2,00 €"), ultimo.texto());
        assertTrue(ultimo.texto().contains("Total por pagar: 3,50 €"), ultimo.texto());
        assertTrue(ultimo.texto().contains("https://quota.exemplo.pt/minhas-dividas.html"));
        assertTrue(ultimo.texto().contains("https://quota.exemplo.pt/conta.html"), "tem de dizer onde desligar");
    }

    @Test
    void contaComEmailPorConfirmarNaoRecebe() {
        Equipa gama = equipa("Gama", new Gestor(UUID.randomUUID(), "gralha@exemplo.pt", "hash", "Ana"));
        dividaService.registarBloco(gama, new BigDecimal("1.50"));
        depoisDoCommit();

        assertTrue(enviados.isEmpty(), "um email por confirmar pode ser uma gralha no registo");
    }

    @Test
    void ligaComAvisosDesligadosNaoManda() {
        liga.setAvisosEmail(false);
        dividaService.registarBloco(alfa, new BigDecimal("1.50"));
        depoisDoCommit();

        assertTrue(enviados.isEmpty());
    }

    @Test
    void treinadorSemContaNaoRecebeNemNoEmailDoConvite() {
        dividaService.registarBloco(beta, new BigDecimal("1.50"));
        depoisDoCommit();

        assertTrue(enviados.isEmpty());
    }

    @Test
    void contaQueDesligouOsAvisosNaoRecebe() {
        contaAlfa.setRecebeAvisos(false);
        dividaService.registarBloco(alfa, new BigDecimal("1.50"));
        depoisDoCommit();

        assertTrue(enviados.isEmpty());
    }

    @Test
    void contaDesativadaNaoRecebe() {
        contaAlfa.setAtivo(false);
        dividaService.registarBloco(alfa, new BigDecimal("1.50"));
        depoisDoCommit();

        assertTrue(enviados.isEmpty());
    }

    @Test
    void blocoDeZeroEurosNaoAvisa() {
        dividaService.registarBloco(alfa, BigDecimal.ZERO);
        depoisDoCommit();

        assertTrue(enviados.isEmpty());
    }

    @Test
    void cobrancaDeEpocaUsaONomeDaCobranca() {
        dividaService.registarCobranca(alfa, "Prémio de Inverno", new BigDecimal("5.00"));
        depoisDoCommit();

        assertEquals(1, enviados.size());
        assertTrue(enviados.get(0).texto().contains("Prémio de Inverno, 5,00 €"), enviados.get(0).texto());
    }

    @Test
    void acertoNegativoDizSeComoCreditoENaoComoDividaNegativa() {
        BlocoDivida bloco = dividaService.registarBloco(alfa, new BigDecimal("1.00"));
        dividaService.resolverBloco(alfa, bloco.getId());
        dividaService.registarAcerto(alfa, "Acerto da jornada 3", new BigDecimal("-0.50"));
        eventos.removeIf(e -> e instanceof BlocoLancado b && b.blocoId().equals(bloco.getId()));
        depoisDoCommit();

        assertEquals(1, enviados.size());
        Enviado aviso = enviados.get(0);
        assertEquals("Liga do Bairro: Acerto da jornada 3 lançado para Alfa", aviso.assunto());
        assertTrue(aviso.texto().contains("a favor de Alfa"), aviso.texto());
        assertTrue(aviso.texto().contains("0,50 € de crédito"), aviso.texto());
        assertFalse(aviso.texto().contains("-0,50"), aviso.texto());
    }

    @Test
    void nomesComHtmlSaoEscapadosNoEmail() {
        alfa.setNome("<b>Alfa</b> & \"Cia\"");
        dividaService.registarBloco(alfa, new BigDecimal("1.00"));
        depoisDoCommit();

        String html = enviados.get(0).html();
        assertFalse(html.contains("<b>Alfa</b>"));
        assertTrue(html.contains("&lt;b&gt;Alfa&lt;/b&gt; &amp; &quot;Cia&quot;"));
    }

    @Test
    void enviosSeguidosRespeitamOCompasso() {
        Equipa gama = equipa("Gama", confirmada(new Gestor(UUID.randomUUID(), "ana@exemplo.pt", "hash", "Ana")));
        dividaService.registarBloco(alfa, new BigDecimal("1.00"));
        dividaService.registarBloco(gama, new BigDecimal("1.00"));
        depoisDoCommit();

        assertEquals(2, enviados.size());
        assertEquals(1, esperas.size(), "o segundo envio espera pelo compasso");
        assertTrue(esperas.get(0) > 0 && esperas.get(0) <= 600);
    }

    @Test
    void umaFalhaAPrepararNaoRebentaAFila() {
        // Um id que não existe: o aviso não sai, e nada é lançado para a fila.
        avisos.aoLancarBloco(new BlocoLancado(UUID.randomUUID(), UUID.randomUUID()));
        assertTrue(enviados.isEmpty());
    }

    // ------------------------------------------------------------ lembrete ---

    @Test
    void lembreteSoVaiParaQuemDeveETemConta() {
        Equipa gama = equipa("Gama", confirmada(new Gestor(UUID.randomUUID(), "ana@exemplo.pt", "hash", "Ana")));
        dividaService.registarBloco(alfa, new BigDecimal("2.00"));
        dividaService.registarBloco(beta, new BigDecimal("1.00"));
        BlocoDivida pago = dividaService.registarBloco(gama, new BigDecimal("1.00"));
        dividaService.resolverBloco(gama, pago.getId());
        eventos.clear();
        liga.setAvisosEmail(false); // o lembrete é um pedido do gestor: não depende disto

        AvisosDeDivida.ResultadoLembrete resultado = avisos.lembrarQuemDeve(liga);
        assertTrue(enviados.isEmpty(), "nada sai antes do commit");
        depoisDoCommit();

        assertEquals(1, resultado.aCaminho());
        assertEquals(List.of("Beta"), resultado.semAviso());
        assertEquals(1, resultado.semDivida());
        assertEquals(1, enviados.size());
        assertEquals("rui@exemplo.pt", enviados.get(0).para());
        assertEquals("Liga do Bairro: lembrete, Alfa deve 2,00 €", enviados.get(0).assunto());
        assertTrue(enviados.get(0).texto().contains("Marta Gestora pediu para te lembrar"));
    }

    @Test
    void segundoLembreteNoMesmoDiaERecusado() {
        dividaService.registarBloco(alfa, new BigDecimal("2.00"));
        eventos.clear();
        avisos.lembrarQuemDeve(liga);
        assertNotNull(liga.getUltimoLembreteEm());

        agora = agora.plus(Duration.ofHours(19));
        assertThrows(PedidosDemaisException.class, () -> avisos.lembrarQuemDeve(liga));

        agora = agora.plus(Duration.ofHours(2));
        assertEquals(1, avisos.lembrarQuemDeve(liga).aCaminho());
    }

    @Test
    void lembreteQueNaoChegaANinguemNaoGastaOTravao() {
        dividaService.registarBloco(beta, new BigDecimal("2.00"));
        eventos.clear();

        AvisosDeDivida.ResultadoLembrete resultado = avisos.lembrarQuemDeve(liga);

        assertEquals(0, resultado.aCaminho());
        assertEquals(List.of("Beta"), resultado.semAviso());
        assertEquals(null, liga.getUltimoLembreteEm());
        assertTrue(eventos.isEmpty());
    }

    @Test
    void creditoNaoContaComoDivida() {
        dividaService.registarAcerto(alfa, "Acerto da jornada 1", new BigDecimal("-1.00"));
        eventos.clear();

        AvisosDeDivida.ResultadoLembrete resultado = avisos.lembrarQuemDeve(liga);

        assertEquals(0, resultado.aCaminho());
        assertEquals(2, resultado.semDivida());
    }

    // ---------------------------------------------------------- pagamentos ---

    @Test
    void avisoDeBlocoLevaComoPagar() {
        liga.definirPagamento("PT50000201231234567890154", "912345678", null);
        dividaService.registarBloco(alfa, new BigDecimal("1.50"));
        depoisDoCommit();

        String texto = enviados.get(0).texto();
        assertTrue(texto.contains("Como pagar:\nIBAN: PT50 0002 0123 1234 5678 9015 4\nMB Way: 912 345 678"), texto);
        assertTrue(enviados.get(0).html().contains("PT50 0002 0123"), "e no HTML");
    }

    @Test
    void jaPagueiAvisaOGestorUmaVezSoEComOValorDosBlocosNovos() {
        BlocoDivida primeiro = dividaService.registarBloco(alfa, new BigDecimal("1.50"));
        dividaService.registarBloco(alfa, new BigDecimal("2.00"));
        dividaService.registarAcerto(alfa, "Acerto da jornada 1", new BigDecimal("-0.50"));
        eventos.clear();
        com.ligarecord.domain.Divida divida = dividaRepository.buscarPorEquipa(alfa).orElseThrow();

        assertEquals(2, dividaService.avisarPagamento(divida).size(), "o crédito não se paga");
        assertNotNull(primeiro.getPagamentoAvisadoEm());
        assertEquals(0, dividaService.avisarPagamento(divida).size(), "duplo clique não marca nada de novo");
        depoisDoCommit();

        assertEquals(1, enviados.size());
        assertEquals("gestora@exemplo.pt", enviados.get(0).para());
        assertEquals("Liga do Bairro: Alfa diz que pagou 3,50 €", enviados.get(0).assunto());
        assertTrue(enviados.get(0).texto().contains("Rui Treinador, treinador de Alfa, diz que pagou 2 blocos"));
        // e continua tudo por pagar: só o gestor confirma
        assertFalse(primeiro.estaResolvido());
    }

    @Test
    void jaPagueiSemAvisosNaLigaNaoMandaEmail() {
        liga.setAvisosEmail(false);
        dividaService.registarBloco(alfa, new BigDecimal("1.50"));
        eventos.clear();
        dividaService.avisarPagamento(dividaRepository.buscarPorEquipa(alfa).orElseThrow());
        depoisDoCommit();

        assertTrue(enviados.isEmpty());
    }

    @Test
    void blocoConfirmadoAntesDeAFilaChegarNaoEntraNoEmail() {
        BlocoDivida bloco = dividaService.registarBloco(alfa, new BigDecimal("1.50"));
        eventos.clear();
        dividaService.avisarPagamento(dividaRepository.buscarPorEquipa(alfa).orElseThrow());
        dividaService.resolverBloco(alfa, bloco.getId());
        depoisDoCommit();

        assertTrue(enviados.isEmpty(), "o gestor já confirmou: não há nada a dizer-lhe");
    }

    @Test
    void naoRecebiTiraAMarcaEPermiteAvisarOutraVez() {
        BlocoDivida bloco = dividaService.registarBloco(alfa, new BigDecimal("1.50"));
        com.ligarecord.domain.Divida divida = dividaRepository.buscarPorEquipa(alfa).orElseThrow();
        dividaService.avisarPagamento(divida);
        dividaService.limparAvisoDePagamento(alfa, bloco.getId());

        assertNull(bloco.getPagamentoAvisadoEm());
        assertEquals(1, dividaService.avisarPagamento(divida).size());
    }
}
