package com.ligarecord.service;

import com.ligarecord.domain.BlocoDivida;
import com.ligarecord.domain.Divida;
import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.Gestor;
import com.ligarecord.domain.Jornada;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.PoteDaLiga;
import com.ligarecord.domain.RegraDivida;
import com.ligarecord.domain.ResultadoJornada;
import com.ligarecord.domain.enums.EstadoDivida;
import com.ligarecord.domain.enums.EstadoEquipa;
import com.ligarecord.repository.DividaRepository;
import com.ligarecord.web.RecursoNaoEncontradoException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Dívidas de equipas, acumuladas em blocos. Sem {@link RegraDivida} definida
 * para a liga, o valor de cada bloco é escrito à mão pelo gestor; com regra,
 * fechar jornadas suficientes fecha um bloco automaticamente, com o valor
 * calculado por escalão de classificação (ver {@link ClassificacaoService}).
 */
@Service
public class DividaService {

    private final DividaRepository dividaRepository;
    private final ClassificacaoService classificacaoService;
    private final ApplicationEventPublisher eventos;

    /** Sem avisos: o que os testes de serviço usam, sem Spring à volta. */
    public DividaService(DividaRepository dividaRepository, ClassificacaoService classificacaoService) {
        this(dividaRepository, classificacaoService, evento -> { });
    }

    @Autowired
    public DividaService(DividaRepository dividaRepository, ClassificacaoService classificacaoService,
                         ApplicationEventPublisher eventos) {
        this.dividaRepository = dividaRepository;
        this.classificacaoService = classificacaoService;
        this.eventos = eventos;
    }

    /**
     * Anuncia um bloco novo, para o aviso ao treinador. O anúncio é ouvido só
     * depois do commit ({@link AvisosDeDivida}): se esta transação voltar
     * atrás, nenhum email sai a falar de dinheiro que não ficou registado.
     */
    private void anunciar(Divida divida, BlocoDivida bloco) {
        eventos.publishEvent(new BlocoLancado(divida.getId(), bloco.getId()));
    }

    /**
     * Acrescenta um novo bloco de período à dívida da equipa, criando a
     * dívida se for o primeiro bloco desta equipa.
     */
    @Transactional
    public BlocoDivida registarBloco(Equipa equipa, BigDecimal valor) {
        if (valor == null || valor.signum() < 0) {
            throw new IllegalArgumentException("O valor do bloco não pode ser negativo.");
        }

        Divida divida = dividaOuNova(equipa);
        BlocoDivida bloco = divida.registarBloco(valor);
        dividaRepository.guardarDivida(divida);
        anunciar(divida, bloco);
        return bloco;
    }

    /**
     * Cobra a inscrição da equipa na liga — uma vez, tipicamente ao ser
     * adicionada. Isolada dos blocos de período (ver {@link BlocoDivida}),
     * mas soma para o mesmo total em dívida da equipa.
     */
    @Transactional
    public BlocoDivida registarInscricao(Equipa equipa, BigDecimal valor) {
        if (valor == null || valor.signum() < 0) {
            throw new IllegalArgumentException("O valor da inscrição não pode ser negativo.");
        }

        Divida divida = dividaOuNova(equipa);
        BlocoDivida bloco = divida.registarInscricao(valor);
        dividaRepository.guardarDivida(divida);
        return bloco;
    }

    /**
     * Acrescenta à dívida da equipa um bloco de uma cobrança com nome próprio —
     * o "Inverno" e o "Verão" de algumas ligas.
     */
    @Transactional
    public BlocoDivida registarCobranca(Equipa equipa, String nome, BigDecimal valor) {
        if (valor == null || valor.signum() < 0) {
            throw new IllegalArgumentException("O valor da cobrança não pode ser negativo.");
        }

        Divida divida = dividaOuNova(equipa);
        BlocoDivida bloco = divida.registarCobranca(nome, valor);
        dividaRepository.guardarDivida(divida);
        anunciar(divida, bloco);
        return bloco;
    }

    /**
     * Lança na dívida da equipa o acerto de uma correção de jornada: positivo
     * se a correção a fez pagar mais, negativo se a fez pagar menos (um
     * crédito). Um acerto de zero não é lançado — não há nada a acertar, e um
     * bloco de 0.00€ na lista só confundia quem a lê.
     */
    @Transactional
    public Optional<BlocoDivida> registarAcerto(Equipa equipa, String nome, BigDecimal valor) {
        if (valor == null) {
            throw new IllegalArgumentException("O valor do acerto é obrigatório.");
        }
        if (valor.signum() == 0) {
            return Optional.empty();
        }

        Divida divida = dividaOuNova(equipa);
        BlocoDivida bloco = divida.registarAcerto(nome, valor);
        dividaRepository.guardarDivida(divida);
        anunciar(divida, bloco);
        return Optional.of(bloco);
    }

    /**
     * Diz se as jornadas fechadas ainda não incluídas num bloco já chegam
     * para fechar um bloco novo, segundo a periodicidade atual da regra.
     * Conta só as pendentes, não o total de sempre: {@link RegraDividaService#definir}
     * é idempotente de propósito, o gestor pode mudar {@code jornadasPorBloco}
     * a meio da época, e uma jornada já somada num bloco anterior
     * (ver {@link Jornada#isIncluidaEmBloco()}) nunca deve voltar a contar.
     */
    public boolean prontoParaFecharBloco(List<Jornada> jornadasPendentes, RegraDivida regra) {
        return jornadasPendentes.size() >= regra.getJornadasPorBloco();
    }

    /**
     * Fecha um bloco de período para a liga inteira com as jornadas ainda
     * pendentes: cada jornada tem a sua própria classificação e o seu
     * próprio valor por escalão, não a classificação geral acumulada desde o
     * início da liga. O que cada equipa ainda ativa paga no bloco é a soma
     * dos valores de cada uma das jornadas que o compõem. Equipas
     * desistentes não voltam a ser cobradas.
     */
    @Transactional
    public void processarFechoBloco(RegraDivida regra, List<Jornada> jornadasDoBloco) {
        Map<Equipa, BigDecimal> totalPorEquipa = new HashMap<>();
        for (Jornada jornada : jornadasDoBloco) {
            List<ResultadoJornada> resultadosAtivos = jornada.getResultadoJ().stream()
                    .filter(resultado -> resultado.getEquipa().getEstado() == EstadoEquipa.ATIVA)
                    .toList();
            // Quem ficou em último NESTA jornada, entre quem ainda paga — uma
            // equipa desistente pode ter ficado pior classificada e não é ela
            // que decide quem leva o valorUltimoManual, já que nunca é cobrada.
            int ultimaPosicao = resultadosAtivos.stream()
                    .mapToInt(ResultadoJornada::getPosicao)
                    .max()
                    .orElse(0);
            for (ResultadoJornada resultado : resultadosAtivos) {
                BigDecimal valor = classificacaoService.calcularValor(regra, resultado.getPosicao(), ultimaPosicao);
                totalPorEquipa.merge(resultado.getEquipa(), valor, BigDecimal::add);
            }
        }
        totalPorEquipa.forEach(this::registarBloco);
    }

    /**
     * Marca um bloco da dívida da equipa como pago. Só o gestor faz isto — não
     * há confirmação nem acção do lado do treinador.
     */
    @Transactional
    public Divida resolverBloco(Equipa equipa, UUID blocoId) {
        Divida divida = buscarDividaOuFalhar(equipa);
        BlocoDivida bloco = divida.getBlocos().stream()
                .filter(b -> b.getId().equals(blocoId))
                .findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Bloco não encontrado."));

        if (bloco.estaResolvido()) {
            throw new IllegalStateException("Este bloco já estava pago.");
        }

        bloco.marcarResolvido();
        divida.atualizarEstado();
        Divida guardada = dividaRepository.guardarDivida(divida);
        eventos.publishEvent(new PagamentoConfirmado(divida.getId(), List.of(bloco.getId())));
        return guardada;
    }

    /**
     * "Já paguei", do lado do treinador: marca o aviso nos blocos pendentes a
     * pagar. Não resolve nada: quem confirma é o gestor. Devolve os blocos
     * marcados agora; só esses fazem sair o email ao gestor.
     */
    @Transactional
    public List<UUID> avisarPagamento(Divida divida) {
        List<UUID> marcados = dividaRepository.avisarPagamento(divida,
                Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS));
        if (!marcados.isEmpty()) {
            eventos.publishEvent(new PagamentoAvisado(divida.getId(), marcados));
        }
        return marcados;
    }

    /** "Não recebi": o gestor tira a marca do treinador. */
    @Transactional
    public Divida limparAvisoDePagamento(Equipa equipa, UUID blocoId) {
        Divida divida = buscarDividaOuFalhar(equipa);
        BlocoDivida bloco = divida.getBlocos().stream()
                .filter(b -> b.getId().equals(blocoId))
                .findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Bloco não encontrado."));
        bloco.limparAvisoDePagamento();
        return dividaRepository.guardarDivida(divida);
    }

    /** A dívida com este id, para o treinador; a autorização é de quem chama. */
    public Optional<Divida> buscarPorId(UUID dividaId) {
        return dividaRepository.buscarPorId(dividaId);
    }

    /**
     * Remove um ou mais blocos da dívida da equipa de uma só vez — para
     * desfazer blocos lançados por engano (valor errado, bloco a mais),
     * pagos ou não. Tudo ou nada: se algum id não pertencer a esta dívida,
     * nada é removido (ver {@link Divida#removerBlocos} para a ressalva
     * sobre blocos automáticos).
     */
    @Transactional
    public Divida removerBlocos(Equipa equipa, List<UUID> blocoIds) {
        if (blocoIds == null || blocoIds.isEmpty()) {
            throw new IllegalArgumentException("Indica pelo menos um bloco para remover.");
        }
        Divida divida = buscarDividaOuFalhar(equipa);
        Set<UUID> pedidos = new HashSet<>(blocoIds);
        Set<UUID> existentes = divida.getBlocos().stream().map(BlocoDivida::getId).collect(Collectors.toSet());
        if (!existentes.containsAll(pedidos)) {
            throw new RecursoNaoEncontradoException("Bloco não encontrado.");
        }
        divida.removerBlocos(pedidos);
        return dividaRepository.guardarDivida(divida);
    }

    /** Marca todos os blocos ainda pendentes da equipa como pagos de uma vez. */
    @Transactional
    public Divida resolverDivida(Equipa equipa) {
        Divida divida = buscarDividaOuFalhar(equipa);

        List<BlocoDivida> pendentes = divida.getBlocos().stream()
                .filter(bloco -> !bloco.estaResolvido())
                .toList();
        pendentes.forEach(BlocoDivida::marcarResolvido);
        divida.setEstado(EstadoDivida.RESOLVIDA);

        Divida guardada = dividaRepository.guardarDivida(divida);
        if (!pendentes.isEmpty()) {
            eventos.publishEvent(new PagamentoConfirmado(divida.getId(),
                    pendentes.stream().map(BlocoDivida::getId).toList()));
        }
        return guardada;
    }

    @Transactional(readOnly = true)
    public BigDecimal calcularTotalDivida(Divida divida) {
        return divida.getBlocos().stream()
                .filter(bloco -> !bloco.estaResolvido())
                .map(BlocoDivida::getValor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * O pote da liga: o que já foi lançado, o que está dado como pago e o que
     * falta receber.
     *
     * <p>Somado bloco a bloco de propósito. O estado da dívida de uma equipa
     * diz só se ainda sobra alguma coisa por pagar, não quanto — uma dívida
     * pendente pode ter blocos já pagos lá dentro, por isso somar por aí dava
     * números errados.
     *
     * <p>Conta tudo: inscrições e blocos de período, e também o que as equipas
     * desistentes deixaram por pagar — continua a fazer falta ao pote.
     */
    @Transactional(readOnly = true)
    public PoteDaLiga calcularPoteDaLiga(Liga liga) {
        BigDecimal pago = BigDecimal.ZERO;
        BigDecimal porPagar = BigDecimal.ZERO;

        for (Divida divida : dividaRepository.listarPorLiga(liga)) {
            for (BlocoDivida bloco : divida.getBlocos()) {
                if (bloco.estaResolvido()) {
                    pago = pago.add(bloco.getValor());
                } else {
                    porPagar = porPagar.add(bloco.getValor());
                }
            }
        }

        return PoteDaLiga.de(pago, porPagar);
    }

    /**
     * As equipas da liga cujo treinador disse que pagou e o gestor ainda não
     * tratou: blocos pendentes com a marca de "já paguei". Uma linha por
     * equipa, com a soma desses blocos e o aviso mais antigo, do mais antigo
     * para o mais recente (quem espera há mais tempo vem primeiro).
     */
    @Transactional(readOnly = true)
    public List<AvisoDePagamento> avisosDePagamento(Liga liga) {
        List<AvisoDePagamento> avisos = new ArrayList<>();
        for (Divida divida : dividaRepository.listarPorLiga(liga)) {
            BigDecimal valor = BigDecimal.ZERO;
            java.time.Instant desde = null;
            for (BlocoDivida bloco : divida.getBlocos()) {
                if (bloco.estaResolvido() || bloco.getPagamentoAvisadoEm() == null) {
                    continue;
                }
                valor = valor.add(bloco.getValor());
                if (desde == null || bloco.getPagamentoAvisadoEm().isBefore(desde)) {
                    desde = bloco.getPagamentoAvisadoEm();
                }
            }
            if (desde != null) {
                avisos.add(new AvisoDePagamento(divida.getEquipa(), valor, desde));
            }
        }
        avisos.sort(java.util.Comparator.comparing(AvisoDePagamento::desde));
        return avisos;
    }

    /** Ver {@link #avisosDePagamento}. */
    public record AvisoDePagamento(Equipa equipa, BigDecimal valor, java.time.Instant desde) {
    }

    /** Soma tudo o que as equipas desta conta (como treinador) ainda devem, em qualquer liga. */
    @Transactional(readOnly = true)
    public BigDecimal calcularTotalTreinador(Gestor conta) {
        return listarPorTreinador(conta).stream()
                .map(this::calcularTotalDivida)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * As dívidas já registadas (com pelo menos um bloco) das equipas que esta
     * conta treina. Uma equipa sem nenhum bloco ainda não aparece aqui — para
     * a lista completa, incluindo essas, ver como {@code MinhasDividasController}
     * percorre antes o Treinador da conta, não a Divida.
     */
    @Transactional(readOnly = true)
    public List<Divida> listarPorTreinador(Gestor conta) {
        return dividaRepository.buscarPorTreinador(conta);
    }

    @Transactional(readOnly = true)
    public List<Divida> listarPorLiga(Liga liga, EstadoDivida estado) {
        return dividaRepository.listarDividas(liga, estado);
    }

    @Transactional(readOnly = true)
    public Optional<Divida> buscarPorEquipa(Equipa equipa) {
        return dividaRepository.buscarPorEquipa(equipa);
    }

    private Divida dividaOuNova(Equipa equipa) {
        return dividaRepository.buscarPorEquipa(equipa)
                .orElseGet(() -> new Divida(UUID.randomUUID(), equipa, EstadoDivida.PENDENTE));
    }

    private Divida buscarDividaOuFalhar(Equipa equipa) {
        return dividaRepository.buscarPorEquipa(equipa)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Esta equipa não tem dívida registada."));
    }
}
