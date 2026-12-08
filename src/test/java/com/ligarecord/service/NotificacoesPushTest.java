package com.ligarecord.service;

import com.ligarecord.domain.Divida;
import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.Gestor;
import com.ligarecord.domain.Jornada;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.SubscricaoPush;
import com.ligarecord.domain.Treinador;
import com.ligarecord.domain.enums.EstadoEquipa;
import com.ligarecord.domain.enums.EstadoLiga;
import com.ligarecord.push.EnviadorPush;
import com.ligarecord.repository.DividaRepositoryImpl;
import com.ligarecord.repository.JornadaRepositoryImpl;
import com.ligarecord.repository.RegraDividaRepositoryImpl;
import com.ligarecord.repository.SubscricaoPushRepositoryImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * As notificações push, sem Spring: os eventos são apanhados numa lista e
 * entregues à mão, como o Spring faria depois do commit.
 */
class NotificacoesPushTest {

    record Enviada(String endpoint, String json) {
    }

    private static class EnviadorDeTeste implements EnviadorPush {
        final List<Enviada> enviadas = new ArrayList<>();
        final Set<String> expiradas = new HashSet<>();
        boolean ligado = true;

        @Override
        public boolean ligado() {
            return ligado;
        }

        @Override
        public String chavePublica() {
            return "chave";
        }

        @Override
        public Resultado enviar(String endpoint, String p256dh, String auth, byte[] mensagem) {
            if (expiradas.contains(endpoint)) {
                return Resultado.EXPIRADA;
            }
            enviadas.add(new Enviada(endpoint, new String(mensagem, StandardCharsets.UTF_8)));
            return Resultado.ENTREGUE;
        }
    }

    private final List<Object> eventos = new ArrayList<>();
    private final EnviadorDeTeste enviador = new EnviadorDeTeste();
    private SubscricaoPushRepositoryImpl subscricoes;
    private DividaRepositoryImpl dividaRepository;
    private DividaService dividaService;
    private JornadaService jornadaService;
    private NotificacoesPush notificacoes;
    private Gestor gestor;
    private Gestor contaAlfa;
    private Liga liga;
    private Equipa alfa;
    private Equipa beta;

    @BeforeEach
    void setUp() {
        dividaRepository = new DividaRepositoryImpl();
        JornadaRepositoryImpl jornadas = new JornadaRepositoryImpl();
        subscricoes = new SubscricaoPushRepositoryImpl();
        dividaService = new DividaService(dividaRepository, new ClassificacaoService(), eventos::add);
        jornadaService = new JornadaService(jornadas, new RegraDividaService(new RegraDividaRepositoryImpl()),
                new CobrancaPeriodoService(new ClassificacaoService(), dividaService), dividaService, eventos::add);
        notificacoes = new NotificacoesPush(dividaRepository, jornadas, subscricoes, enviador,
                TransactionOperations.withoutTransaction(), new JantarService(new ClassificacaoService()));

        gestor = new Gestor(UUID.randomUUID(), "gestora@exemplo.pt", "hash", "Marta");
        liga = new Liga(UUID.randomUUID(), "Liga do Bairro", 10, EstadoLiga.ATIVA, gestor);
        contaAlfa = new Gestor(UUID.randomUUID(), "rui@exemplo.pt", "hash", "Rui");
        alfa = equipa("Alfa", contaAlfa);
        beta = equipa("Beta", null);
        aparelho(contaAlfa, "https://fcm.googleapis.com/fcm/send/rui-telemovel");
        aparelho(gestor, "https://fcm.googleapis.com/fcm/send/marta");
    }

    private Equipa equipa(String nome, Gestor conta) {
        Treinador treinador = new Treinador(UUID.randomUUID(), "Treinador " + nome);
        treinador.setConta(conta);
        Equipa equipa = new Equipa(UUID.randomUUID(), nome, treinador, liga, EstadoEquipa.ATIVA);
        liga.adicionarEquipa(equipa);
        return equipa;
    }

    private void aparelho(Gestor conta, String endpoint) {
        subscricoes.guardar(new SubscricaoPush(UUID.randomUUID(), conta, endpoint, "p256dh", "auth"));
    }

    private void depoisDoCommit() {
        List<Object> pendentes = new ArrayList<>(eventos);
        eventos.clear();
        for (Object evento : pendentes) {
            if (evento instanceof BlocoLancado e) {
                notificacoes.aoLancarBloco(e);
            } else if (evento instanceof PagamentoAvisado e) {
                notificacoes.aoAvisarPagamento(e);
            } else if (evento instanceof PagamentoConfirmado e) {
                notificacoes.aoConfirmarPagamento(e);
            } else if (evento instanceof JornadaFechada e) {
                notificacoes.aoFecharJornada(e);
            }
        }
    }

    @Test
    void blocoNovoChegaAoTelemovelDoTreinador() {
        dividaService.registarBloco(alfa, new BigDecimal("1.50"));
        dividaService.registarBloco(alfa, new BigDecimal("2.00"));
        depoisDoCommit();

        assertEquals(2, enviador.enviadas.size());
        Enviada ultima = enviador.enviadas.get(1);
        assertEquals("https://fcm.googleapis.com/fcm/send/rui-telemovel", ultima.endpoint());
        assertTrue(ultima.json().contains("\"titulo\":\"Liga do Bairro: Alfa deve 2,00 €\""), ultima.json());
        assertTrue(ultima.json().contains("Por pagar: 3,50 €."), ultima.json());
        assertTrue(ultima.json().contains("\"url\":\"/minhas-dividas.html\""), ultima.json());
    }

    @Test
    void naoDependeDosAvisosPorEmailNemDoEmailConfirmado() {
        assertFalse(liga.isAvisosEmail());
        assertFalse(contaAlfa.isEmailVerificado());

        dividaService.registarBloco(alfa, new BigDecimal("1.00"));
        depoisDoCommit();

        assertEquals(1, enviador.enviadas.size());
    }

    @Test
    void equipaSemContaOuContaDesativadaNaoRecebe() {
        dividaService.registarBloco(beta, new BigDecimal("1.00"));
        contaAlfa.setAtivo(false);
        dividaService.registarBloco(alfa, new BigDecimal("1.00"));
        depoisDoCommit();

        assertTrue(enviador.enviadas.isEmpty());
    }

    @Test
    void blocoDeZeroNaoAvisa() {
        dividaService.registarBloco(alfa, BigDecimal.ZERO);
        depoisDoCommit();

        assertTrue(enviador.enviadas.isEmpty());
    }

    @Test
    void jaPagueiAvisaOGestorEConfirmarAvisaOTreinador() {
        dividaService.registarBloco(alfa, new BigDecimal("1.50"));
        depoisDoCommit();
        enviador.enviadas.clear();

        Divida divida = dividaService.buscarPorEquipa(alfa).orElseThrow();
        dividaService.avisarPagamento(divida);
        depoisDoCommit();
        assertEquals(1, enviador.enviadas.size());
        assertEquals("https://fcm.googleapis.com/fcm/send/marta", enviador.enviadas.getFirst().endpoint());
        assertTrue(enviador.enviadas.getFirst().json().contains("Alfa diz que pagou 1,50 €"));

        dividaService.resolverDivida(alfa);
        depoisDoCommit();
        assertEquals(2, enviador.enviadas.size());
        Enviada confirmado = enviador.enviadas.get(1);
        assertEquals("https://fcm.googleapis.com/fcm/send/rui-telemovel", confirmado.endpoint());
        assertTrue(confirmado.json().contains("Pagamento confirmado: 1,50 €"), confirmado.json());
        assertTrue(confirmado.json().contains("Não deves nada."), confirmado.json());
    }

    @Test
    void resolverUmaDividaJaPagaNaoAvisaOutraVez() {
        dividaService.registarBloco(alfa, new BigDecimal("1.50"));
        dividaService.resolverDivida(alfa);
        depoisDoCommit();
        enviador.enviadas.clear();

        dividaService.resolverDivida(alfa);
        depoisDoCommit();

        assertTrue(enviador.enviadas.isEmpty());
    }

    @Test
    void jornadaFechadaDizATodosOsTreinadoresAPosicaoDaEquipaDeles() {
        Gestor contaBeta = new Gestor(UUID.randomUUID(), "ana@exemplo.pt", "hash", "Ana");
        beta.getTreinador().setConta(contaBeta);
        aparelho(contaBeta, "https://updates.push.services.mozilla.com/wpush/v2/ana");

        Jornada jornada = jornadaService.abrirJornada(liga);
        jornadaService.inserirResultado(jornada, alfa, 3);
        jornadaService.inserirResultado(jornada, beta, 1);
        jornadaService.fecharJornada(jornada);
        depoisDoCommit();

        assertEquals(2, enviador.enviadas.size());
        String paraRui = enviador.enviadas.stream()
                .filter(e -> e.endpoint().endsWith("rui-telemovel")).findFirst().orElseThrow().json();
        String paraAna = enviador.enviadas.stream()
                .filter(e -> e.endpoint().endsWith("/ana")).findFirst().orElseThrow().json();
        assertTrue(paraRui.contains("Alfa ficou em 1.º, com 3 pontos."), paraRui);
        assertTrue(paraAna.contains("Beta ficou em 2.º, com 1 ponto."), paraAna);
        assertTrue(paraAna.contains("Liga do Bairro: Treino 1 fechada"), paraAna);
    }

    @Test
    void quemEntraNaZonaDoJantarFicaASaberNaMesmaNotificacao() {
        Equipa c = equipa("C", null);
        Equipa d = equipa("D", null);
        Equipa e = equipa("E", null);
        Equipa f = equipa("F", null);
        Jornada primeira = jornadaService.abrirJornada(liga);
        int pontos = 6;
        for (Equipa equipa : List.of(alfa, beta, c, d, e, f)) {
            jornadaService.inserirResultado(primeira, equipa, pontos--);
        }
        jornadaService.fecharJornada(primeira);
        depoisDoCommit();
        enviador.enviadas.clear();

        // Alfa (6) faz 0 e cai para a zona: fica com 6, atrás de todos menos ninguém.
        Jornada segunda = jornadaService.abrirJornada(liga);
        jornadaService.inserirResultado(segunda, alfa, 0);
        jornadaService.inserirResultado(segunda, beta, 10);
        jornadaService.inserirResultado(segunda, c, 9);
        jornadaService.inserirResultado(segunda, d, 8);
        jornadaService.inserirResultado(segunda, e, 7);
        jornadaService.inserirResultado(segunda, f, 6);
        jornadaService.fecharJornada(segunda);
        depoisDoCommit();

        assertEquals(1, enviador.enviadas.size());
        String json = enviador.enviadas.getFirst().json();
        assertTrue(json.contains("entraste na zona do jantar"), json);
        assertTrue(json.contains("Alfa ficou em 6.º, com 0 pontos."), json);
    }

    @Test
    void jornadaEmpatadaSoAvisaQuandoODesempateAFecha() {
        Jornada jornada = jornadaService.abrirJornada(liga);
        jornadaService.inserirResultado(jornada, alfa, 2);
        jornadaService.inserirResultado(jornada, beta, 2);
        jornadaService.fecharJornada(jornada);
        depoisDoCommit();
        assertTrue(enviador.enviadas.isEmpty(), "em desempate ainda não há posições finais");

        jornadaService.resolverDesempate(jornada, List.of(beta.getId(), alfa.getId()));
        depoisDoCommit();
        assertEquals(1, enviador.enviadas.size());
        assertTrue(enviador.enviadas.getFirst().json().contains("Alfa ficou em 2.º"));
    }

    @Test
    void umAparelhoQueJaNaoExisteEApagado() {
        enviador.expiradas.add("https://fcm.googleapis.com/fcm/send/rui-telemovel");
        aparelho(contaAlfa, "https://fcm.googleapis.com/fcm/send/rui-portatil");

        dividaService.registarBloco(alfa, new BigDecimal("1.00"));
        depoisDoCommit();

        assertEquals(1, enviador.enviadas.size());
        assertEquals(List.of("https://fcm.googleapis.com/fcm/send/rui-portatil"),
                subscricoes.listarDoGestor(contaAlfa.getId()).stream().map(SubscricaoPush::getEndpoint).toList());
    }

    @Test
    void comOPushDesligadoNaoFazNada() {
        enviador.ligado = false;
        dividaService.registarBloco(alfa, new BigDecimal("1.00"));
        depoisDoCommit();

        assertTrue(enviador.enviadas.isEmpty());
    }

    @Test
    void nomesComAspasSaemEmJsonValido() throws Exception {
        Equipa aspas = equipa("Os \"Tascos\"", contaAlfa);
        dividaService.registarBloco(aspas, new BigDecimal("1.00"));
        depoisDoCommit();

        var lido = new com.fasterxml.jackson.databind.ObjectMapper().readTree(enviador.enviadas.getFirst().json());
        assertEquals("Liga do Bairro: Os \"Tascos\" deve 1,00 €", lido.get("titulo").asText());
    }
}
