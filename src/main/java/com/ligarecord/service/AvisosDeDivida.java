package com.ligarecord.service;

import com.ligarecord.config.ConfiguracaoDeAvisos;
import com.ligarecord.domain.BlocoDivida;
import com.ligarecord.domain.Divida;
import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.Gestor;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.Treinador;
import com.ligarecord.email.EnviadorDeEmail;
import com.ligarecord.email.ModeloDeEmail;
import com.ligarecord.repository.DividaRepository;
import com.ligarecord.repository.LigaRepository;
import com.ligarecord.web.PedidosDemaisException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Os avisos por email aos treinadores: quando sai um bloco novo para a equipa
 * deles, e quando o gestor carrega em "Lembrar quem deve".
 *
 * <p><b>Quem recebe.</b> Só o treinador com conta na aplicação (aceitou um
 * convite e entrou), com a conta ativa e com os avisos ligados na própria
 * conta. O email que o gestor escreveu para o convite não serve: essa pessoa
 * nunca aceitou nada, e o endereço pode até estar errado. Vai para o email da
 * conta, que é onde ela entra.
 *
 * <p><b>Quando.</b> Os avisos de bloco só saem se o gestor os tiver ligado
 * nessa liga ({@link Liga#isAvisosEmail()}). O lembrete é um pedido explícito
 * do gestor e não depende disso, mas tem um travão de um por dia.
 *
 * <p><b>Como.</b> Depois do commit, numa fila de uma thread só
 * ({@link ConfiguracaoDeAvisos}), com um compasso entre envios. Depois do
 * commit, porque um email a falar de dinheiro que voltou atrás é pior do que
 * email nenhum; fora do pedido, porque fechar uma jornada não pode ficar à
 * espera de vinte envios.
 */
@Component
public class AvisosDeDivida {

    private static final Logger LOG = LoggerFactory.getLogger(AvisosDeDivida.class);

    /** O "um por dia" do lembrete, com folga para quem o faz sempre à mesma hora. */
    static final Duration INTERVALO_ENTRE_LEMBRETES = Duration.ofHours(20);

    /** O Resend aceita poucos pedidos por segundo; isto mantém-nos abaixo. */
    private static final long COMPASSO_MS = 600;

    /** Um email pronto a sair: só texto, nada que precise de uma transação. */
    public record Aviso(String para, ModeloDeEmail.Mensagem mensagem) {
    }

    /** Os lembretes de um pedido, a enviar depois do commit. */
    public record LembretesPedidos(List<Aviso> avisos) {
    }

    /** O que o gestor fica a saber depois de pedir o lembrete. */
    public record ResultadoLembrete(int aCaminho, List<String> semAviso, int semDivida) {
    }

    private final DividaRepository dividaRepository;
    private final LigaRepository ligaRepository;
    private final EnviadorDeEmail email;
    private final LinksDaAplicacao links;
    private final TransactionOperations transacao;
    private final ApplicationEventPublisher eventos;
    private final Clock relogio;
    private final Consumer<Long> esperar;
    private long ultimoEnvio = 0;

    @Autowired
    public AvisosDeDivida(DividaRepository dividaRepository, LigaRepository ligaRepository, EnviadorDeEmail email,
                          LinksDaAplicacao links, PlatformTransactionManager transacoes,
                          ApplicationEventPublisher eventos) {
        this(dividaRepository, ligaRepository, email, links, apenasLeitura(transacoes), eventos, Clock.systemUTC(),
                AvisosDeDivida::dormir);
    }

    /** Para os testes: sem transações a sério, com relógio e espera controlados. */
    AvisosDeDivida(DividaRepository dividaRepository, LigaRepository ligaRepository, EnviadorDeEmail email,
                   LinksDaAplicacao links, TransactionOperations transacao, ApplicationEventPublisher eventos,
                   Clock relogio, Consumer<Long> esperar) {
        this.dividaRepository = dividaRepository;
        this.ligaRepository = ligaRepository;
        this.email = email;
        this.links = links;
        this.transacao = transacao;
        this.eventos = eventos;
        this.relogio = relogio;
        this.esperar = esperar;
    }

    private static TransactionOperations apenasLeitura(PlatformTransactionManager transacoes) {
        TransactionTemplate template = new TransactionTemplate(transacoes);
        template.setReadOnly(true);
        return template;
    }

    // ------------------------------------------------------------- blocos ---

    /**
     * Ouve cada bloco novo, já com a transação que o criou fechada. Corre na
     * fila dos avisos, e por isso abre a sua própria transação para ler.
     *
     * <p>{@code fallbackExecution}: um bloco lançado fora de uma transação
     * (não acontece hoje, todos os caminhos são {@code @Transactional}) avisa
     * à mesma em vez de se perder sem ninguém dar por isso.
     */
    @Async(ConfiguracaoDeAvisos.FILA_DE_AVISOS)
    @TransactionalEventListener(fallbackExecution = true)
    public void aoLancarBloco(BlocoLancado evento) {
        try {
            Optional<Aviso> aviso = transacao.execute(estado -> prepararAvisoDeBloco(evento));
            if (aviso != null) {
                aviso.ifPresent(this::enviar);
            }
        } catch (RuntimeException e) {
            // Numa thread da fila ninguém apanha a exceção: sem isto perdia-se
            // calada. O id do bloco chega para a encontrar; o email não entra.
            LOG.error("Falhou o aviso do bloco {}: {}", evento.blocoId(), e.getMessage());
        }
    }

    Optional<Aviso> prepararAvisoDeBloco(BlocoLancado evento) {
        Optional<Divida> talvez = dividaRepository.buscarPorId(evento.dividaId());
        if (talvez.isEmpty()) {
            return Optional.empty();
        }
        Divida divida = talvez.get();
        Optional<BlocoDivida> bloco = divida.getBlocos().stream()
                .filter(b -> b.getId().equals(evento.blocoId()))
                .findFirst();
        // Um bloco já apagado, ou de 0,00 € (o primeiro escalão não paga
        // nada), não tem nada para dizer a ninguém.
        if (bloco.isEmpty() || bloco.get().getValor().signum() == 0) {
            return Optional.empty();
        }
        Equipa equipa = divida.getEquipa();
        Liga liga = equipa.getLiga();
        if (!liga.isAvisosEmail()) {
            return Optional.empty();
        }
        return destinatario(equipa).map(conta -> new Aviso(conta.getEmail(), ModeloDeEmail.avisoDeBloco(
                conta.getNome(), equipa.getNome(), liga.getNome(),
                nomeDoBloco(bloco.get()), bloco.get().getValor(), totalPendente(divida),
                comoPagar(liga), links.minhasDividas(), links.conta())));
    }

    // ---------------------------------------------------------- já paguei ---

    /**
     * Um treinador disse que pagou: email ao gestor da liga, se a liga tiver
     * os avisos ligados e a conta do gestor os receber. O valor é o dos
     * blocos marcados agora, e só dos que ainda estão por confirmar quando a
     * fila chega a ele.
     */
    @Async(ConfiguracaoDeAvisos.FILA_DE_AVISOS)
    @TransactionalEventListener(fallbackExecution = true)
    public void aoAvisarPagamento(PagamentoAvisado evento) {
        try {
            Optional<Aviso> aviso = transacao.execute(estado -> prepararAvisoDePagamento(evento));
            if (aviso != null) {
                aviso.ifPresent(this::enviar);
            }
        } catch (RuntimeException e) {
            LOG.error("Falhou o aviso de pagamento da dívida {}: {}", evento.dividaId(), e.getMessage());
        }
    }

    Optional<Aviso> prepararAvisoDePagamento(PagamentoAvisado evento) {
        Optional<Divida> talvez = dividaRepository.buscarPorId(evento.dividaId());
        if (talvez.isEmpty()) {
            return Optional.empty();
        }
        Divida divida = talvez.get();
        Equipa equipa = divida.getEquipa();
        Liga liga = equipa.getLiga();
        Gestor gestor = liga.getGestor();
        if (!liga.isAvisosEmail() || gestor == null || !gestor.isAtivo() || !gestor.isRecebeAvisos()
                || !gestor.isEmailVerificado()) {
            return Optional.empty();
        }
        List<BlocoDivida> porConfirmar = divida.getBlocos().stream()
                .filter(b -> evento.blocoIds().contains(b.getId()))
                .filter(b -> !b.estaResolvido() && b.getPagamentoAvisadoEm() != null)
                .toList();
        if (porConfirmar.isEmpty()) {
            return Optional.empty();
        }
        BigDecimal valor = porConfirmar.stream().map(BlocoDivida::getValor).reduce(BigDecimal.ZERO, BigDecimal::add);
        Treinador treinador = equipa.getTreinador();
        String quem = treinador != null && treinador.getConta() != null
                ? treinador.getConta().getNome() : "O treinador";
        return Optional.of(new Aviso(gestor.getEmail(), ModeloDeEmail.pagamentoAvisado(
                gestor.getNome(), quem, equipa.getNome(), liga.getNome(), valor, porConfirmar.size(),
                links.painel(), links.conta())));
    }

    // ------------------------------------------------------------ lembrete ---

    /**
     * "Lembrar quem deve": um email a cada treinador cuja equipa tenha alguma
     * coisa por pagar. Prepara as mensagens aqui, dentro da transação do
     * pedido, e só as manda depois do commit.
     *
     * <p>O travão de um por dia só gasta quando sai pelo menos um aviso: um
     * lembrete que não chegou a ninguém (ninguém com conta, ninguém a dever)
     * não pode deixar o gestor um dia à espera para tentar outra vez.
     */
    @Transactional
    public ResultadoLembrete lembrarQuemDeve(Liga liga) {
        Instant agora = relogio.instant();
        Instant limite = agora.minus(INTERVALO_ENTRE_LEMBRETES);
        // Primeiro uma verificação barata, para recusar logo sem preparar
        // mensagens; a que conta é a reserva atómica mais abaixo.
        Instant ultimo = liga.getUltimoLembreteEm();
        if (ultimo != null && !ultimo.isBefore(limite)) {
            throw lembreteRecente();
        }

        Map<UUID, Divida> porEquipa = new HashMap<>();
        dividaRepository.listarPorLiga(liga).forEach(divida -> porEquipa.put(divida.getEquipa().getId(), divida));

        List<Aviso> avisos = new ArrayList<>();
        List<String> semAviso = new ArrayList<>();
        int semDivida = 0;
        String nomeGestor = liga.getGestor().getNome();
        for (Equipa equipa : liga.getEquipas().stream()
                .sorted(java.util.Comparator.comparing(Equipa::getNome)).toList()) {
            Divida divida = porEquipa.get(equipa.getId());
            BigDecimal total = divida == null ? BigDecimal.ZERO : totalPendente(divida);
            if (total.signum() <= 0) {
                semDivida++;
                continue;
            }
            Optional<Gestor> conta = destinatario(equipa);
            if (conta.isEmpty()) {
                semAviso.add(equipa.getNome());
                continue;
            }
            avisos.add(new Aviso(conta.get().getEmail(), ModeloDeEmail.lembreteDeDivida(
                    conta.get().getNome(), equipa.getNome(), liga.getNome(), nomeGestor, total,
                    comoPagar(liga), links.minhasDividas(), links.conta())));
        }

        if (!avisos.isEmpty()) {
            if (!ligaRepository.reservarLembrete(liga, agora, limite)) {
                throw lembreteRecente();
            }
            eventos.publishEvent(new LembretesPedidos(List.copyOf(avisos)));
        }
        return new ResultadoLembrete(avisos.size(), semAviso, semDivida);
    }

    private static PedidosDemaisException lembreteRecente() {
        return new PedidosDemaisException(
                "Já foi enviado um lembrete desta liga nas últimas 20 horas. Tenta outra vez amanhã.");
    }

    @Async(ConfiguracaoDeAvisos.FILA_DE_AVISOS)
    @TransactionalEventListener
    public void aoPedirLembretes(LembretesPedidos pedido) {
        pedido.avisos().forEach(aviso -> {
            try {
                enviar(aviso);
            } catch (RuntimeException e) {
                LOG.error("Falhou um lembrete de dívida: {}", e.getMessage());
            }
        });
    }

    // ------------------------------------------------------------- comum ---

    /**
     * A conta que recebe os avisos desta equipa, se houver: a do treinador,
     * ativa, com os avisos ligados.
     */
    static Optional<Gestor> destinatario(Equipa equipa) {
        Treinador treinador = equipa.getTreinador();
        if (treinador == null || treinador.getConta() == null) {
            return Optional.empty();
        }
        Gestor conta = treinador.getConta();
        // Um email por confirmar pode ser uma gralha no registo: os avisos
        // levam nomes e valores da liga, e não vão para a caixa de um estranho.
        if (!conta.isAtivo() || !conta.isRecebeAvisos() || !conta.isEmailVerificado()) {
            return Optional.empty();
        }
        return Optional.of(conta);
    }

    /** As instruções de pagamento da liga, se o gestor as tiver deixado. */
    static String comoPagar(Liga liga) {
        return DadosDePagamento.comoPagar(liga);
    }

    private static BigDecimal totalPendente(Divida divida) {
        return divida.getBlocos().stream()
                .filter(bloco -> !bloco.estaResolvido())
                .map(BlocoDivida::getValor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** O nome que o treinador reconhece: o da cobrança ou do acerto, ou o número do bloco. */
    static String nomeDoBloco(BlocoDivida bloco) {
        if (bloco.getNome() != null && !bloco.getNome().isBlank()) {
            return bloco.getNome();
        }
        return "Bloco " + bloco.getNumeroBloco();
    }

    /** Um de cada vez, com o compasso: a fila tem uma thread só, por isso não há corrida aqui. */
    private void enviar(Aviso aviso) {
        long desde = System.currentTimeMillis() - ultimoEnvio;
        if (ultimoEnvio > 0 && desde < COMPASSO_MS) {
            esperar.accept(COMPASSO_MS - desde);
        }
        email.enviar(aviso.para(), aviso.mensagem().assunto(), aviso.mensagem().texto(), aviso.mensagem().html());
        ultimoEnvio = System.currentTimeMillis();
    }

    private static void dormir(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
