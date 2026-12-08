package com.ligarecord.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ligarecord.domain.BlocoDivida;
import com.ligarecord.domain.Divida;
import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.Gestor;
import com.ligarecord.domain.Jornada;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.ResultadoJornada;
import com.ligarecord.domain.SubscricaoPush;
import com.ligarecord.domain.Treinador;
import com.ligarecord.domain.enums.EstadoEquipa;
import com.ligarecord.domain.enums.EstadoJornada;
import com.ligarecord.domain.enums.EstadoJornadaTreino;
import com.ligarecord.email.ModeloDeEmail;
import com.ligarecord.push.ConfiguracaoDePush;
import com.ligarecord.push.EnviadorPush;
import com.ligarecord.repository.DividaRepository;
import com.ligarecord.repository.JornadaRepository;
import com.ligarecord.repository.SubscricaoPushRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * As notificações push: o que aparece no telemóvel de quem as ligou.
 *
 * <p><b>Quando.</b> Bloco novo e pagamento confirmado, ao treinador; "já
 * paguei", ao gestor; jornada fechada, aos treinadores da liga, com a posição
 * da equipa deles.
 *
 * <p><b>Quem recebe.</b> Quem ligou as notificações num aparelho, com a conta
 * ativa. Ao contrário do email, não depende de a liga ter os avisos ligados
 * nem de o email estar confirmado: foi a própria pessoa que as pediu, naquele
 * aparelho, e desliga-as lá quando quiser.
 *
 * <p><b>Como.</b> Depois do commit, numa fila própria, como os emails. Um
 * aparelho que o serviço de push diz já não existir é apagado logo.
 */
@Component
public class NotificacoesPush {

    private static final Logger LOG = LoggerFactory.getLogger(NotificacoesPush.class);

    /** Uma notificação para uma conta, pronta a cifrar e a mandar para cada aparelho dela. */
    public record Notificacao(UUID contaId, String titulo, String texto, String url, String etiqueta) {
    }

    private final DividaRepository dividaRepository;
    private final JornadaRepository jornadaRepository;
    private final SubscricaoPushRepository subscricoes;
    private final EnviadorPush enviador;
    private final TransactionOperations transacao;
    private final JantarService jantarService;
    private final ObjectMapper json = new ObjectMapper();

    @Autowired
    public NotificacoesPush(DividaRepository dividaRepository, JornadaRepository jornadaRepository,
                            SubscricaoPushRepository subscricoes, EnviadorPush enviador,
                            PlatformTransactionManager transacoes, JantarService jantarService) {
        this(dividaRepository, jornadaRepository, subscricoes, enviador, new TransactionTemplate(transacoes),
                jantarService);
    }

    /** Para os testes: sem transações a sério. */
    NotificacoesPush(DividaRepository dividaRepository, JornadaRepository jornadaRepository,
                     SubscricaoPushRepository subscricoes, EnviadorPush enviador, TransactionOperations transacao,
                     JantarService jantarService) {
        this.jantarService = jantarService;
        this.dividaRepository = dividaRepository;
        this.jornadaRepository = jornadaRepository;
        this.subscricoes = subscricoes;
        this.enviador = enviador;
        this.transacao = transacao;
    }

    // ------------------------------------------------------------ ouvidos ---

    @Async(ConfiguracaoDePush.FILA_DE_PUSH)
    @TransactionalEventListener(fallbackExecution = true)
    public void aoLancarBloco(BlocoLancado evento) {
        tratar("bloco " + evento.blocoId(), () -> notificacoesDeBloco(evento));
    }

    @Async(ConfiguracaoDePush.FILA_DE_PUSH)
    @TransactionalEventListener(fallbackExecution = true)
    public void aoAvisarPagamento(PagamentoAvisado evento) {
        tratar("já paguei " + evento.dividaId(), () -> notificacoesDeJaPaguei(evento));
    }

    @Async(ConfiguracaoDePush.FILA_DE_PUSH)
    @TransactionalEventListener(fallbackExecution = true)
    public void aoConfirmarPagamento(PagamentoConfirmado evento) {
        tratar("pagamento " + evento.dividaId(), () -> notificacoesDePagamentoConfirmado(evento));
    }

    @Async(ConfiguracaoDePush.FILA_DE_PUSH)
    @TransactionalEventListener(fallbackExecution = true)
    public void aoFecharJornada(JornadaFechada evento) {
        tratar("jornada " + evento.jornadaId(), () -> notificacoesDeJornada(evento));
    }

    /**
     * Prepara dentro de uma transação (as entidades são preguiçosas) e envia
     * fora dela, para uma ligação lenta ao serviço de push não segurar a base.
     */
    private void tratar(String oQue, java.util.function.Supplier<List<Notificacao>> preparar) {
        if (!enviador.ligado()) {
            return;
        }
        try {
            List<Envio> envios = transacao.execute(estado -> paraOsAparelhos(preparar.get()));
            if (envios != null) {
                envios.forEach(this::enviar);
            }
        } catch (RuntimeException e) {
            LOG.error("Falhou a notificação push ({}): {}", oQue, e.getMessage());
        }
    }

    // ---------------------------------------------------------- conteúdos ---

    List<Notificacao> notificacoesDeBloco(BlocoLancado evento) {
        Optional<Divida> talvez = dividaRepository.buscarPorId(evento.dividaId());
        if (talvez.isEmpty()) {
            return List.of();
        }
        Divida divida = talvez.get();
        Optional<BlocoDivida> bloco = divida.getBlocos().stream()
                .filter(b -> b.getId().equals(evento.blocoId())).findFirst();
        if (bloco.isEmpty() || bloco.get().getValor().signum() == 0) {
            return List.of();
        }
        Equipa equipa = divida.getEquipa();
        Liga liga = equipa.getLiga();
        BigDecimal valor = bloco.get().getValor();
        String titulo = valor.signum() < 0
                ? liga.getNome() + ": crédito de " + ModeloDeEmail.euros(valor.negate())
                : liga.getNome() + ": " + equipa.getNome() + " deve " + ModeloDeEmail.euros(valor);
        String texto = AvisosDeDivida.nomeDoBloco(bloco.get()) + ". " + linhaDoTotal(totalPendente(divida));
        return contaDoTreinador(equipa)
                .map(conta -> List.of(new Notificacao(conta.getId(), titulo, texto, "/minhas-dividas.html",
                        "divida-" + divida.getId())))
                .orElse(List.of());
    }

    List<Notificacao> notificacoesDeJaPaguei(PagamentoAvisado evento) {
        Optional<Divida> talvez = dividaRepository.buscarPorId(evento.dividaId());
        if (talvez.isEmpty()) {
            return List.of();
        }
        Divida divida = talvez.get();
        Equipa equipa = divida.getEquipa();
        Liga liga = equipa.getLiga();
        Gestor gestor = liga.getGestor();
        List<BlocoDivida> porConfirmar = divida.getBlocos().stream()
                .filter(b -> evento.blocoIds().contains(b.getId()))
                .filter(b -> !b.estaResolvido() && b.getPagamentoAvisadoEm() != null)
                .toList();
        if (gestor == null || !gestor.isAtivo() || porConfirmar.isEmpty()) {
            return List.of();
        }
        return List.of(new Notificacao(gestor.getId(),
                equipa.getNome() + " diz que pagou " + ModeloDeEmail.euros(somar(porConfirmar)),
                "Na " + liga.getNome() + ". Confirma na aba Dívidas quando o dinheiro chegar.",
                "/", "pagamento-" + divida.getId()));
    }

    List<Notificacao> notificacoesDePagamentoConfirmado(PagamentoConfirmado evento) {
        Optional<Divida> talvez = dividaRepository.buscarPorId(evento.dividaId());
        if (talvez.isEmpty()) {
            return List.of();
        }
        Divida divida = talvez.get();
        List<BlocoDivida> pagos = divida.getBlocos().stream()
                .filter(b -> evento.blocoIds().contains(b.getId()) && b.estaResolvido())
                .toList();
        BigDecimal valor = somar(pagos);
        if (valor.signum() <= 0) {
            return List.of();
        }
        Equipa equipa = divida.getEquipa();
        Liga liga = equipa.getLiga();
        String texto = "O gestor da " + liga.getNome() + " marcou como pago. " + linhaDoTotal(totalPendente(divida));
        return contaDoTreinador(equipa)
                .map(conta -> List.of(new Notificacao(conta.getId(),
                        "Pagamento confirmado: " + ModeloDeEmail.euros(valor), texto,
                        "/minhas-dividas.html", "divida-" + divida.getId())))
                .orElse(List.of());
    }

    List<Notificacao> notificacoesDeJornada(JornadaFechada evento) {
        Optional<Jornada> talvez = jornadaRepository.buscarPorId(evento.jornadaId());
        if (talvez.isEmpty() || talvez.get().getEstadoJ() != EstadoJornada.FECHADA) {
            return List.of();
        }
        Jornada jornada = talvez.get();
        Liga liga = jornada.getLiga();
        String nomeJornada = (jornada.getTipoJornada() == EstadoJornadaTreino.TREINO ? "Treino " : "Jornada ")
                + jornada.getNumJornada();
        // Quem entrou ou saiu da zona do jantar com esta jornada leva isso na
        // mesma notificação: duas seguidas para a mesma jornada era ruído.
        Map<UUID, Integer> jantar = jantarService == null ? Map.of() : jantarService.mudancasDeZona(liga, jornada);
        List<Notificacao> notificacoes = new ArrayList<>();
        for (ResultadoJornada resultado : jornada.getResultadoJ()) {
            Equipa equipa = resultado.getEquipa();
            if (equipa.getEstado() != EstadoEquipa.ATIVA) {
                continue;
            }
            Integer mudanca = jantar.get(equipa.getId());
            String titulo = liga.getNome() + ": " + nomeJornada + " fechada";
            String texto = equipa.getNome() + " ficou em " + resultado.getPosicao() + ".º, com "
                    + resultado.getPontuacao() + (resultado.getPontuacao() == 1 ? " ponto." : " pontos.");
            if (mudanca != null && mudanca > 0) {
                titulo = liga.getNome() + ": entraste na zona do jantar 🍽️";
                texto += " Na geral, está agora entre os que pagam o jantar.";
            } else if (mudanca != null && mudanca < 0) {
                titulo = liga.getNome() + ": fugiste do jantar! 🏃";
                texto += " Na geral, saiu da zona do jantar.";
            }
            String tituloFinal = titulo;
            String textoFinal = texto;
            contaDoTreinador(equipa).ifPresent(conta -> notificacoes.add(new Notificacao(conta.getId(),
                    tituloFinal, textoFinal, "/minhas-ligas.html", "jornada-" + liga.getId())));
        }
        return notificacoes;
    }

    // ------------------------------------------------------------- envio ---

    /** Uma notificação já em JSON, para um aparelho. Só texto: sai da transação. */
    record Envio(String endpoint, String p256dh, String auth, byte[] mensagem) {
    }

    private List<Envio> paraOsAparelhos(List<Notificacao> notificacoes) {
        List<Envio> envios = new ArrayList<>();
        for (Notificacao n : notificacoes) {
            byte[] mensagem = emJson(n);
            for (SubscricaoPush s : subscricoes.listarDoGestor(n.contaId())) {
                envios.add(new Envio(s.getEndpoint(), s.getP256dh(), s.getAuth(), mensagem));
            }
        }
        return envios;
    }

    private void enviar(Envio envio) {
        EnviadorPush.Resultado resultado = enviador.enviar(envio.endpoint(), envio.p256dh(), envio.auth(),
                envio.mensagem());
        if (resultado == EnviadorPush.Resultado.EXPIRADA) {
            // O browser deixou de a ter (desinstalou, limpou os dados, saiu
            // da conta): sem isto ficava a falhar para sempre a cada envio.
            subscricoes.apagarPorEndpoint(envio.endpoint());
        }
    }

    byte[] emJson(Notificacao n) {
        Map<String, String> corpo = new LinkedHashMap<>();
        corpo.put("titulo", n.titulo());
        corpo.put("texto", n.texto());
        corpo.put("url", n.url());
        corpo.put("etiqueta", n.etiqueta());
        try {
            return json.writeValueAsString(corpo).getBytes(StandardCharsets.UTF_8);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------ comum ---

    /** A conta do treinador da equipa, se tiver e estiver ativa. */
    private static Optional<Gestor> contaDoTreinador(Equipa equipa) {
        Treinador treinador = equipa.getTreinador();
        if (treinador == null || treinador.getConta() == null || !treinador.getConta().isAtivo()) {
            return Optional.empty();
        }
        return Optional.of(treinador.getConta());
    }

    private static BigDecimal totalPendente(Divida divida) {
        return somar(divida.getBlocos().stream().filter(b -> !b.estaResolvido()).toList());
    }

    private static BigDecimal somar(List<BlocoDivida> blocos) {
        return blocos.stream().map(BlocoDivida::getValor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String linhaDoTotal(BigDecimal total) {
        if (total.signum() < 0) {
            return "Crédito na liga: " + ModeloDeEmail.euros(total.negate()) + ".";
        }
        if (total.signum() == 0) {
            return "Não deves nada.";
        }
        return "Por pagar: " + ModeloDeEmail.euros(total) + ".";
    }
}
