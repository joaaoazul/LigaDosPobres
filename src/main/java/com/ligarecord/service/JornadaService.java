package com.ligarecord.service;

import com.ligarecord.domain.CorrecaoJornada;
import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.Jornada;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.RegraDivida;
import com.ligarecord.domain.ResultadoJornada;
import com.ligarecord.domain.enums.EstadoEquipa;
import com.ligarecord.domain.enums.EstadoJornada;
import com.ligarecord.domain.enums.EstadoJornadaTreino;
import com.ligarecord.domain.enums.EstadoLiga;
import com.ligarecord.repository.JornadaRepository;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class JornadaService {

    private static final int NUMERO_JORNADAS_TREINO = 5;

    /**
     * A ordem de uma jornada: quem desistiu vai sempre depois de quem ainda
     * joga, e dentro de cada grupo manda a pontuação, da maior para a menor.
     *
     * <p>As desistentes não são cobradas, mas enquanto ocupavam um lugar no
     * meio da tabela empurravam para baixo — e para valores mais caros — as
     * equipas que ainda pagam. O mesmo critério que a classificação geral já
     * usava; aqui faltava.
     *
     * <p>Está num sítio só porque é usado a fechar a jornada e outra vez a
     * resolver o desempate. Enquanto a conta esteve escrita duas vezes, as
     * duas cópias discordaram — e foi assim que nasceram dois dos bugs de
     * dinheiro que esta classe já teve.
     */
    private static final Comparator<ResultadoJornada> ORDEM_NA_JORNADA =
            Comparator.comparing((ResultadoJornada resultado) -> desistente(resultado))
                    .thenComparing(Comparator.comparingInt(ResultadoJornada::getPontuacao).reversed());

    private static boolean desistente(ResultadoJornada resultado) {
        return resultado.getEquipa().getEstado() == EstadoEquipa.DESISTENTE;
    }

    private JornadaRepository jornadaRepository;
    private final RegraDividaService regraDividaService;
    private final CobrancaPeriodoService cobrancaPeriodoService;
    private final DividaService dividaService;
    private final ApplicationEventPublisher eventos;

    /** Sem notificações: o que os testes de serviço usam, sem Spring à volta. */
    public JornadaService(JornadaRepository jornadaRepository,
                          RegraDividaService regraDividaService,
                          CobrancaPeriodoService cobrancaPeriodoService,
                          DividaService dividaService){
        this(jornadaRepository, regraDividaService, cobrancaPeriodoService, dividaService, evento -> { });
    }

    @Autowired
    public JornadaService(JornadaRepository jornadaRepository,
                          RegraDividaService regraDividaService,
                          CobrancaPeriodoService cobrancaPeriodoService,
                          DividaService dividaService,
                          ApplicationEventPublisher eventos){
        this.jornadaRepository = jornadaRepository;
        this.regraDividaService = regraDividaService;
        this.cobrancaPeriodoService = cobrancaPeriodoService;
        this.dividaService = dividaService;
        this.eventos = eventos;
    }

    /**
     * Abre a próxima jornada da liga. As primeiras {@value #NUMERO_JORNADAS_TREINO}
     * jornadas são de treino, as seguintes são oficiais. Cada tipo tem a sua
     * própria numeração.
     */
    @Transactional
    public Jornada abrirJornada(Liga liga){
        if (liga == null){
            throw new IllegalArgumentException("Não existe uma liga disponível");
        }

        if (liga.getEstado() != EstadoLiga.ATIVA){
            throw new IllegalStateException("Não é possível abrir jornadas numa liga desativada.");
        }

        if (existeJornadaAberta(liga)){
            throw new IllegalStateException("Já existe uma jornada aberta nesta liga.");
        }

        int countTreino = 0;
        int countOficial = 0;
        for(int i = 0; i < liga.getJornadas().size(); i++){
            if(liga.getJornadas().get(i).iseTreino()){
                countTreino++;
            } else {
                countOficial++;
            }
        }

        int jornadaAtual;
        EstadoJornadaTreino tipoJornada;

        if(countTreino < NUMERO_JORNADAS_TREINO){
            tipoJornada = EstadoJornadaTreino.TREINO;
            jornadaAtual = countTreino + 1;
        } else {
            tipoJornada = EstadoJornadaTreino.OFICIAL;
            jornadaAtual = countOficial + 1;
        }

        Jornada jornada = new Jornada(
                UUID.randomUUID(),
                jornadaAtual,
                EstadoJornada.ABERTA,
                tipoJornada,
                liga
        );

        liga.adicionarJornada(jornada);
        jornadaRepository.guardar(jornada);

        return jornada;
    }

    @Transactional
    public ResultadoJornada inserirResultado(Jornada jornada, Equipa equipa, int pontuacao){
        if(jornada == null){
            throw new IllegalArgumentException("Não existe uma jornada válida.");
        }
        if(equipa == null){
            throw new IllegalArgumentException("A equipa é obrigatória.");
        }
        if(jornada.getEstadoJ() == EstadoJornada.FECHADA){
            throw new IllegalStateException("A jornada já está fechada.");
        }
        // Sem isto, mexer nas pontuações depois de o empate ter sido detetado
        // invalidava-o em silêncio: o empate deixava de existir (ou passavam a
        // ser outras equipas) e o desempate submetido a seguir já não batia
        // certo com nada.
        if(jornada.getEstadoJ() == EstadoJornada.DESEMPATE){
            throw new IllegalStateException(
                    "Esta jornada está à espera de desempate. Resolve o empate antes de mexer nas pontuações.");
        }
        if(equipa.getEstado() != EstadoEquipa.ATIVA){
            throw new IllegalStateException("Não é possível inserir resultados de uma equipa desistente.");
        }
        if(pontuacao < 0){
            throw new IllegalArgumentException("A pontuação não pode ser negativa.");
        }

        for(ResultadoJornada existente : jornada.getResultadoJ()){
            if(existente.getEquipa().getId().equals(equipa.getId())){
                existente.setPontuacao(pontuacao);
                jornadaRepository.guardar(jornada);
                return existente;
            }
        }

        ResultadoJornada resultado = new ResultadoJornada(
                UUID.randomUUID(),
                equipa,
                jornada,
                pontuacao,
                0,
                false
        );

        jornada.adicionarResultado(resultado);
        jornadaRepository.guardar(jornada);

        return resultado;
    }

    /**
     * Fecha a jornada e atribui as posições por ordem decrescente de pontuação.
     *
     * <p>Se sobrarem equipas empatadas, a jornada NÃO fecha: fica em
     * {@link EstadoJornada#DESEMPATE} à espera de {@link #resolverDesempate},
     * e nenhum bloco de dívida é cobrado. É de propósito — o valor de cada
     * bloco sai da posição de cada equipa na jornada, por isso cobrar antes de
     * o empate estar desfeito era cobrar a mais a umas e a menos a outras, e
     * já com o dinheiro registado não havia forma limpa de corrigir.
     */
    @Transactional
    public Jornada fecharJornada(Jornada jornada){
        if(jornada == null){
            throw new IllegalArgumentException("Não existe uma jornada válida.");
        }
        if(jornada.getEstadoJ() == EstadoJornada.FECHADA){
            throw new IllegalStateException("Esta jornada já se encontra fechada.");
        }
        if(jornada.getEstadoJ() == EstadoJornada.DESEMPATE){
            throw new IllegalStateException(
                    "Esta jornada está à espera de desempate. Resolve o empate para a fechar.");
        }
        if(jornada.getResultadoJ().isEmpty()){
            throw new IllegalStateException("Não é possível fechar uma jornada sem resultados.");
        }

        atribuirPosicoesPorPontuacao(jornada);

        if(!resultadosEmpatados(jornada).isEmpty()){
            jornada.setEstadoJ(EstadoJornada.DESEMPATE);
            jornadaRepository.guardar(jornada);
            return jornada;
        }

        jornada.setEstadoJ(EstadoJornada.FECHADA);
        jornadaRepository.guardar(jornada);

        fecharBlocoSeForACaso(jornada);
        cobrarPeriodoSeForACaso(jornada);
        eventos.publishEvent(new JornadaFechada(jornada.getId()));

        return jornada;
    }

    /**
     * Desfaz o empate de uma jornada com a ordem que o gestor deu, fecha-a, e
     * só então deixa o bloco ser cobrado.
     *
     * <p>{@code ordem} tem de conter exactamente as equipas empatadas. A
     * pontuação continua a mandar na ordenação; a ordem dada só decide entre
     * quem tem a mesma pontuação, por isso uma lista mal ordenada nunca
     * consegue trocar equipas entre pontuações diferentes.
     */
    @Transactional
    public Jornada resolverDesempate(Jornada jornada, List<UUID> ordem){
        if(jornada == null){
            throw new IllegalArgumentException("Não existe uma jornada válida.");
        }
        if(jornada.getEstadoJ() != EstadoJornada.DESEMPATE){
            throw new IllegalStateException("Esta jornada não está à espera de desempate.");
        }
        if(ordem == null || ordem.isEmpty()){
            throw new IllegalArgumentException("Indica a ordem das equipas empatadas.");
        }

        List<ResultadoJornada> empatados = resultadosEmpatados(jornada);
        Set<UUID> equipasEmpatadas = empatados.stream()
                .map(resultado -> resultado.getEquipa().getId())
                .collect(Collectors.toSet());
        Set<UUID> equipasIndicadas = new HashSet<>(ordem);

        if(equipasIndicadas.size() != ordem.size() || !equipasIndicadas.equals(equipasEmpatadas)){
            throw new IllegalArgumentException(
                    "A ordem tem de indicar, uma só vez, exactamente as equipas empatadas.");
        }

        Map<UUID, Integer> lugarNaOrdem = new HashMap<>();
        for(int i = 0; i < ordem.size(); i++){
            lugarNaOrdem.put(ordem.get(i), i);
        }

        // A mesma ordem do fecho — desistentes no fundo, e só depois a
        // pontuação — com a ordem que o gestor deu a decidir entre iguais.
        // Sem o primeiro critério, resolver o desempate desfazia o que o fecho
        // tinha acabado de fazer e devolvia as desistentes ao meio da tabela.
        List<ResultadoJornada> ordenados = new ArrayList<>(jornada.getResultadoJ());
        ordenados.sort(ORDEM_NA_JORNADA
                .thenComparingInt(resultado -> lugarNaOrdem.getOrDefault(resultado.getEquipa().getId(), 0)));

        // Já não há posições partilhadas: depois do desempate cada equipa tem
        // a sua, e é essa que o fecho do bloco vai cobrar.
        for(int i = 0; i < ordenados.size(); i++){
            ordenados.get(i).setPosicao(i + 1);
        }
        empatados.forEach(resultado -> resultado.setDesempateManual(true));

        jornada.setEstadoJ(EstadoJornada.FECHADA);
        jornadaRepository.guardar(jornada);

        fecharBlocoSeForACaso(jornada);
        cobrarPeriodoSeForACaso(jornada);
        eventos.publishEvent(new JornadaFechada(jornada.getId()));

        return jornada;
    }

    /**
     * Devolve ao estado aberto uma jornada fechada por engano.
     *
     * <p>Só a última jornada da liga pode ser reaberta: reabrir uma mais
     * antiga deixava a época com um buraco no meio, com jornadas mais
     * recentes já fechadas a assumir resultados que deixaram de ser os
     * finais. E só antes de qualquer dinheiro sair dela — uma jornada já
     * incluída num bloco de dívida fechado, ou que já disparou uma cobrança
     * de período, fica presa: não há forma limpa de devolver dinheiro já
     * registado (o mesmo motivo que trava o fecho de uma jornada em
     * desempate, ver {@link #fecharJornada}).
     */
    @Transactional
    public Jornada reabrirJornada(Jornada jornada){
        if(jornada == null){
            throw new IllegalArgumentException("Não existe uma jornada válida.");
        }
        if(jornada.getEstadoJ() != EstadoJornada.FECHADA){
            throw new IllegalStateException("Só é possível reabrir uma jornada fechada.");
        }
        if(jornada.getLiga().getEstado() != EstadoLiga.ATIVA){
            throw new IllegalStateException("Não é possível reabrir jornadas numa liga desativada.");
        }

        Jornada ultima = jornada.getLiga().getJornadas().stream()
                .max(Jornada.ORDEM_CRONOLOGICA)
                .orElse(null);
        if(!jornada.equals(ultima)){
            throw new IllegalStateException("Só a última jornada da liga pode ser reaberta.");
        }
        if(jornada.isIncluidaEmBloco()){
            throw new IllegalStateException(
                    "Esta jornada já entrou num bloco de dívida fechado e não pode ser reaberta.");
        }
        if(temCobrancaDePeriodoJaCobrada(jornada)){
            throw new IllegalStateException(
                    "Esta jornada já disparou uma cobrança de período e não pode ser reaberta.");
        }

        jornada.setEstadoJ(EstadoJornada.ABERTA);
        // As posições e a marca de desempate manual eram do fecho anterior;
        // o próximo fecho (com as pontuações que forem, iguais ou não) volta
        // a decidi-las do zero.
        jornada.getResultadoJ().forEach(resultado -> {
            resultado.setPosicao(0);
            resultado.setDesempateManual(false);
        });
        jornadaRepository.guardar(jornada);

        return jornada;
    }

    /**
     * Corrige as pontuações de uma jornada já fechada, seja ela qual for, e
     * acerta o dinheiro que já tenha saído dela.
     *
     * <p>É a alternativa a {@link #reabrirJornada} para tudo o que esta não
     * cobre: jornadas antigas e jornadas já cobradas. Antes disto, uma
     * pontuação errada numa delas só se corrigia na base de dados.
     *
     * <p><b>O dinheiro não se reescreve, acerta-se.</b> Os blocos já lançados
     * ficam como estão (podem até já estar pagos); a diferença entre o que cada
     * equipa pagou por esta jornada e o que devia ter pago entra na dívida dela
     * como um bloco de acerto, positivo ou negativo. Assim fica à vista o que
     * aconteceu, e nada do que já foi pago muda de figura.
     *
     * <p>As duas contas — a de antes e a de depois — são feitas da mesma
     * maneira e com a regra de hoje, e só a diferença é lançada. Se a conta de
     * antes fosse a posição gravada, uma equipa que entretanto desistiu (e que
     * por isso hoje vai para o fundo) mudava as posições de quem está abaixo
     * dela, e lançava acertos a equipas cuja pontuação ninguém tocou.
     * Desistentes não levam acertos, tal como não são cobradas.
     *
     * <p>Se as pontuações novas deixarem equipas empatadas, {@code ordem} tem
     * de as trazer todas, pela ordem que ficam — a mesma regra de
     * {@link #resolverDesempate}: a jornada fechada nunca fica com um empate
     * por desfazer.
     *
     * <p>As cobranças de época (o "Inverno") já feitas não são recalculadas:
     * saem da classificação geral, que esta correção pode ter mudado, mas o
     * que foi cobrado nelas dependia de toda a tabela nesse momento. Ficam
     * nos avisos, para o gestor decidir.
     */
    @Transactional
    public CorrecaoDeJornada corrigirJornada(Jornada jornada, Map<UUID, Integer> pontuacoes, List<UUID> ordem) {
        if (jornada == null) {
            throw new IllegalArgumentException("Não existe uma jornada válida.");
        }
        if (jornada.getEstadoJ() != EstadoJornada.FECHADA) {
            throw new IllegalStateException(
                    "Só se corrigem jornadas fechadas. Numa jornada aberta, basta mudar a pontuação.");
        }
        Liga liga = jornada.getLiga();
        if (liga.getEstado() != EstadoLiga.ATIVA) {
            throw new IllegalStateException("Não é possível corrigir jornadas numa liga desativada.");
        }
        if (pontuacoes == null || pontuacoes.isEmpty()) {
            throw new IllegalArgumentException("Indica pelo menos uma pontuação a corrigir.");
        }

        Map<UUID, ResultadoJornada> porEquipa = new HashMap<>();
        jornada.getResultadoJ().forEach(resultado -> porEquipa.put(resultado.getEquipa().getId(), resultado));
        pontuacoes.forEach((equipaId, pontos) -> {
            if (!porEquipa.containsKey(equipaId)) {
                throw new IllegalArgumentException("Só se corrigem equipas que já têm resultado nesta jornada.");
            }
            if (pontos == null || pontos < 0) {
                throw new IllegalArgumentException("A pontuação não pode ser negativa.");
            }
        });

        Map<UUID, Integer> antes = new HashMap<>();
        porEquipa.forEach((equipaId, resultado) -> antes.put(equipaId, resultado.getPontuacao()));
        Map<UUID, Integer> depois = new HashMap<>(antes);
        depois.putAll(pontuacoes);
        if (depois.equals(antes)) {
            throw new IllegalArgumentException("As pontuações são as mesmas de antes: não há nada a corrigir.");
        }

        Map<UUID, Integer> lugarNaOrdem = validarOrdemDaCorrecao(jornada, depois, ordem);

        // As posições de antes, refeitas com as pontuações de antes. O que
        // desempatava antes era a posição gravada.
        Map<UUID, Integer> posicoesAntes = posicoesCom(jornada, antes,
                Comparator.comparingInt(ResultadoJornada::getPosicao));
        // E as de depois, com o desempate que o gestor deu para quem ficar
        // empatado (e a posição antiga como último critério, que só decide
        // entre desistentes).
        Map<UUID, Integer> posicoesDepois = posicoesCom(jornada, depois,
                Comparator.comparingInt((ResultadoJornada resultado) ->
                                lugarNaOrdem.getOrDefault(resultado.getEquipa().getId(), 0))
                        .thenComparingInt(ResultadoJornada::getPosicao));

        List<CorrecaoDeJornada.Acerto> acertos = acertarDinheiro(jornada, posicoesAntes, posicoesDepois);
        List<String> avisos = cobrancasDeEpocaAfetadas(jornada);

        String descricao = descreverCorrecao(jornada, antes, depois);
        String detalheGestor = descreverDinheiro(acertos, avisos);

        // Só agora se mexe na jornada: tudo o que podia recusar o pedido já
        // passou. Os blocos de acerto e isto vão na mesma transação.
        for (ResultadoJornada resultado : jornada.getResultadoJ()) {
            UUID equipaId = resultado.getEquipa().getId();
            resultado.setPontuacao(depois.get(equipaId));
            resultado.setPosicao(posicoesDepois.get(equipaId));
            resultado.setDesempateManual(lugarNaOrdem.containsKey(equipaId));
        }
        CorrecaoJornada registo = jornada.registarCorrecao(descricao, detalheGestor);
        jornadaRepository.guardar(jornada);

        return new CorrecaoDeJornada(jornada, registo, acertos, avisos);
    }

    /**
     * Confere a ordem dada para os empates que as pontuações novas deixam, e
     * devolve o lugar de cada equipa nela. Sem empates, não pode vir ordem
     * nenhuma: uma ordem para um empate que já não existe é sinal de que o
     * gestor estava a olhar para uma tabela que já mudou.
     */
    private Map<UUID, Integer> validarOrdemDaCorrecao(Jornada jornada, Map<UUID, Integer> pontuacoes,
                                                      List<UUID> ordem) {
        Set<UUID> empatadas = jornada.getResultadoJ().stream()
                .filter(resultado -> !desistente(resultado))
                .collect(Collectors.groupingBy(resultado -> pontuacoes.get(resultado.getEquipa().getId())))
                .values().stream()
                .filter(grupo -> grupo.size() > 1)
                .flatMap(List::stream)
                .map(resultado -> resultado.getEquipa().getId())
                .collect(Collectors.toSet());
        List<UUID> dada = ordem == null ? List.of() : ordem;

        if (empatadas.isEmpty()) {
            if (!dada.isEmpty()) {
                throw new IllegalArgumentException(
                        "Com estas pontuações já não há empates: não é preciso indicar ordem nenhuma.");
            }
            return Map.of();
        }
        if (dada.isEmpty()) {
            throw new IllegalArgumentException(
                    "Com estas pontuações ficam equipas empatadas: indica a ordem em que ficam.");
        }
        Set<UUID> indicadas = new HashSet<>(dada);
        if (indicadas.size() != dada.size() || !indicadas.equals(empatadas)) {
            throw new IllegalArgumentException(
                    "A ordem tem de indicar, uma só vez, exactamente as equipas empatadas.");
        }

        Map<UUID, Integer> lugar = new HashMap<>();
        for (int i = 0; i < dada.size(); i++) {
            lugar.put(dada.get(i), i + 1);
        }
        return lugar;
    }

    /**
     * As posições da jornada se as pontuações fossem estas: a ordem de
     * sempre ({@link #ORDEM_NA_JORNADA}), com {@code desempate} a decidir
     * entre pontuações iguais. Entre quem joga, cada equipa fica com a sua
     * posição; só as desistentes com a mesma pontuação a partilham, como no
     * fecho normal.
     */
    private Map<UUID, Integer> posicoesCom(Jornada jornada, Map<UUID, Integer> pontuacoes,
                                           Comparator<ResultadoJornada> desempate) {
        Comparator<ResultadoJornada> ordemDestas = Comparator
                .comparing((ResultadoJornada resultado) -> desistente(resultado))
                .thenComparing(Comparator.comparingInt(
                        (ResultadoJornada resultado) -> pontuacoes.get(resultado.getEquipa().getId())).reversed())
                .thenComparing(desempate);

        List<ResultadoJornada> ordenados = new ArrayList<>(jornada.getResultadoJ());
        ordenados.sort(ordemDestas);

        Map<UUID, Integer> posicoes = new HashMap<>();
        ResultadoJornada anterior = null;
        int posicao = 0;
        for (int i = 0; i < ordenados.size(); i++) {
            ResultadoJornada resultado = ordenados.get(i);
            boolean partilha = anterior != null
                    && desistente(resultado) && desistente(anterior)
                    && pontuacoes.get(resultado.getEquipa().getId())
                        .equals(pontuacoes.get(anterior.getEquipa().getId()));
            if (!partilha) {
                posicao = i + 1;
            }
            posicoes.put(resultado.getEquipa().getId(), posicao);
            anterior = resultado;
        }
        return posicoes;
    }

    /**
     * Lança a diferença de valor de cada equipa ativa, se esta jornada já
     * tiver entrado num bloco cobrado. Uma jornada fechada mas ainda à espera
     * do seu bloco não precisa de nada: quando o bloco fechar, já lê as
     * posições corrigidas.
     */
    private List<CorrecaoDeJornada.Acerto> acertarDinheiro(Jornada jornada,
                                                           Map<UUID, Integer> posicoesAntes,
                                                           Map<UUID, Integer> posicoesDepois) {
        if (!jornada.isIncluidaEmBloco()) {
            return List.of();
        }
        Optional<RegraDivida> regra = regraDividaService.buscarPorLiga(jornada.getLiga());
        if (regra.isEmpty()) {
            return List.of();
        }

        List<ResultadoJornada> ativos = jornada.getResultadoJ().stream()
                .filter(resultado -> !desistente(resultado))
                .sorted(Comparator.comparing(resultado -> resultado.getEquipa().getNome()))
                .toList();
        int ultimaAntes = maiorPosicao(ativos, posicoesAntes);
        int ultimaDepois = maiorPosicao(ativos, posicoesDepois);

        List<CorrecaoDeJornada.Acerto> acertos = new ArrayList<>();
        for (ResultadoJornada resultado : ativos) {
            Equipa equipa = resultado.getEquipa();
            BigDecimal antes = regra.get().valorDaPosicao(posicoesAntes.get(equipa.getId()), ultimaAntes);
            BigDecimal depois = regra.get().valorDaPosicao(posicoesDepois.get(equipa.getId()), ultimaDepois);
            BigDecimal diferenca = depois.subtract(antes);
            if (diferenca.signum() != 0) {
                dividaService.registarAcerto(equipa, nomeDoAcerto(jornada), diferenca);
                acertos.add(new CorrecaoDeJornada.Acerto(equipa, diferenca));
            }
        }
        return acertos;
    }

    private static int maiorPosicao(List<ResultadoJornada> ativos, Map<UUID, Integer> posicoes) {
        return ativos.stream().mapToInt(resultado -> posicoes.get(resultado.getEquipa().getId())).max().orElse(0);
    }

    static String nomeDoAcerto(Jornada jornada) {
        return "Acerto da jornada " + jornada.getNumJornada() + (jornada.iseTreino() ? " (treino)" : "");
    }

    /**
     * As cobranças de época já feitas cuja classificação geral contava com
     * esta jornada. Não se recalculam (ver {@link #corrigirJornada}); diz-se.
     */
    private List<String> cobrancasDeEpocaAfetadas(Jornada jornada) {
        Liga liga = jornada.getLiga();
        boolean contaNaGeral = !jornada.iseTreino() || liga.isPontosTreinoContam();
        if (!contaNaGeral) {
            return List.of();
        }
        return regraDividaService.buscarPorLiga(liga)
                .map(regra -> regra.getCobrancas().stream()
                        .filter(cobranca -> cobranca.estaCobrada())
                        .filter(cobranca -> jornada.iseTreino()
                                || cobranca.getJornadaOficial() >= jornada.getNumJornada())
                        .map(cobranca -> "A cobrança \"" + cobranca.getNome()
                                + "\" já foi feita com a classificação de antes desta correção e não é"
                                + " recalculada. Se mudou quem paga o quê, acerta à mão na aba Dívidas.")
                        .toList())
                .orElse(List.of());
    }

    /** O que mudou nas pontuações, equipa a equipa, por ordem alfabética. */
    private static String descreverCorrecao(Jornada jornada, Map<UUID, Integer> antes, Map<UUID, Integer> depois) {
        StringBuilder texto = new StringBuilder();
        jornada.getResultadoJ().stream()
                .filter(resultado -> !antes.get(resultado.getEquipa().getId())
                        .equals(depois.get(resultado.getEquipa().getId())))
                .sorted(Comparator.comparing(resultado -> resultado.getEquipa().getNome()))
                .forEach(resultado -> {
                    UUID id = resultado.getEquipa().getId();
                    texto.append(resultado.getEquipa().getNome()).append(": ")
                            .append(antes.get(id)).append(" → ").append(depois.get(id)).append(" pontos\n");
                });
        return texto.toString().strip();
    }

    /** Os acertos em euros e os avisos: a parte do registo que só o gestor vê. */
    private static String descreverDinheiro(List<CorrecaoDeJornada.Acerto> acertos, List<String> avisos) {
        StringBuilder texto = new StringBuilder();
        if (!acertos.isEmpty()) {
            texto.append("Acertos:");
            acertos.forEach(acerto -> texto.append("\n  ").append(acerto.equipa().getNome()).append(" ")
                    .append(acerto.valor().signum() > 0 ? "+" : "")
                    .append(String.format(java.util.Locale.forLanguageTag("pt-PT"), "%.2f €", acerto.valor())));
            texto.append('\n');
        }
        avisos.forEach(aviso -> texto.append(aviso).append('\n'));
        return texto.toString().strip();
    }

    private boolean temCobrancaDePeriodoJaCobrada(Jornada jornada) {
        if (jornada.iseTreino()) {
            return false;
        }
        return regraDividaService.buscarPorLiga(jornada.getLiga())
                .map(regra -> regra.getCobrancas().stream()
                        .anyMatch(cobranca -> cobranca.estaCobrada()
                                && cobranca.getJornadaOficial() == jornada.getNumJornada()))
                .orElse(false);
    }

    /**
     * Posições por {@link #ORDEM_NA_JORNADA}, com os empatados a partilhar a
     * posição — mas uma desistente nunca partilha posição com quem ainda joga,
     * mesmo tendo feito a mesma pontuação: são grupos diferentes da tabela.
     */
    private void atribuirPosicoesPorPontuacao(Jornada jornada){
        List<ResultadoJornada> ordenados = new ArrayList<>(jornada.getResultadoJ());
        ordenados.sort(ORDEM_NA_JORNADA);

        int posicao = 0;
        ResultadoJornada anterior = null;
        for(int i = 0; i < ordenados.size(); i++){
            ResultadoJornada resultado = ordenados.get(i);
            if(anterior == null
                    || resultado.getPontuacao() != anterior.getPontuacao()
                    || desistente(resultado) != desistente(anterior)){
                posicao = i + 1;
            }
            resultado.setPosicao(posicao);
            anterior = resultado;
        }
    }

    /**
     * Os resultados que partilham pontuação com pelo menos outro, entre quem
     * ainda joga.
     *
     * <p>As desistentes ficam de fora: vão todas para o fundo da tabela por
     * {@link #ORDEM_NA_JORNADA} e não são cobradas, por isso a ordem entre
     * elas não decide dinheiro nenhum — e obrigar o gestor a desempatar uma
     * equipa que já saiu da prova era pedir-lhe trabalho para nada. É o mesmo
     * que as cobranças de época já fazem.
     */
    private List<ResultadoJornada> resultadosEmpatados(Jornada jornada){
        return jornada.getResultadoJ().stream()
                .filter(resultado -> !desistente(resultado))
                .collect(Collectors.groupingBy(ResultadoJornada::getPontuacao))
                .values().stream()
                .filter(grupo -> grupo.size() > 1)
                .flatMap(List::stream)
                .toList();
    }

    /**
     * Sem regra de dívida definida para a liga, não há cobrança automática
     * nenhuma — o gestor continua a fechar blocos à mão.
     */
    /**
     * As cobranças presas a esta jornada — o "Inverno" e o "Verão".
     *
     * <p>Só as oficiais as disparam, e pelo número oficial: as de treino podem
     * ser mais ou menos do que se espera, e uma cobrança que escorregue uma
     * jornada é dinheiro cobrado no sítio errado.
     *
     * <p>Se houver empate na classificação geral entre equipas que pagariam
     * valores diferentes, a cobrança fica por fazer até o gestor desempatar —
     * ver {@link CobrancaPeriodoService}.
     */
    private void cobrarPeriodoSeForACaso(Jornada jornada) {
        if (jornada.iseTreino()) {
            return;
        }
        Liga liga = jornada.getLiga();
        regraDividaService.buscarPorLiga(liga).ifPresent(regra ->
                regra.getCobrancas().stream()
                        .filter(cobranca -> !cobranca.estaCobrada())
                        .filter(cobranca -> cobranca.getJornadaOficial() == jornada.getNumJornada())
                        .forEach(cobranca -> cobrancaPeriodoService.cobrarSePuder(cobranca, liga)));
    }

    private void fecharBlocoSeForACaso(Jornada jornada) {
        Liga liga = jornada.getLiga();
        regraDividaService.buscarPorLiga(liga).ifPresent(regra -> {
            List<Jornada> pendentes = jornadasPendentesDeBloco(liga, regra);
            if (dividaService.prontoParaFecharBloco(pendentes, regra)) {
                dividaService.processarFechoBloco(regra, pendentes);
                pendentes.forEach(j -> {
                    j.setIncluidaEmBloco(true);
                    jornadaRepository.guardar(j);
                });
            }
        });
    }

    /**
     * As jornadas já fechadas da liga que ainda não entraram em nenhum
     * bloco, e que a regra desta liga manda cobrar. Basta o estado
     * {@link Jornada#isIncluidaEmBloco()}: como cada
     * jornada fica marcada assim que o seu bloco fecha, isto não depende da
     * ordem de {@code liga.getJornadas()} nem se perde se o gestor mudar
     * {@code jornadasPorBloco} a meio da época.
     */
    private List<Jornada> jornadasPendentesDeBloco(Liga liga, RegraDivida regra) {
        return liga.getJornadas().stream()
                .filter(j -> j.getEstadoJ() == EstadoJornada.FECHADA && !j.isIncluidaEmBloco())
                // Há ligas em que o treino não se paga. Nessas, uma jornada de
                // treino nunca é candidata a bloco nenhum — e fica por marcar,
                // o que só tem consequência se o gestor ligar a cobrança de
                // treino mais tarde: as que ficaram para trás entram no bloco
                // seguinte. É o mesmo que já acontece ao mudar as jornadas por
                // bloco a meio da época, e é dele a decisão.
                .filter(j -> regra.isCobraTreino() || !j.iseTreino())
                .toList();
    }

    public boolean verificaSeTreino(Jornada jornada){
        if(jornada == null){
            throw new IllegalArgumentException("Não existe uma jornada válida.");
        } else return jornada.iseTreino();
    }

    private boolean existeJornadaAberta(Liga liga){
        for(Jornada jornada : liga.getJornadas()){
            if(jornada.getEstadoJ() != EstadoJornada.FECHADA){
                return true;
            }
        }
        return false;
    }
}
