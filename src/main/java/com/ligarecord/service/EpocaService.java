package com.ligarecord.service;

import com.ligarecord.domain.ClassificacaoGeral;
import com.ligarecord.domain.CobrancaValor;
import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.EscalaValor;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.RegraDivida;
import com.ligarecord.domain.Treinador;
import com.ligarecord.domain.enums.EscalaDivida;
import com.ligarecord.domain.enums.EstadoEquipa;
import com.ligarecord.domain.enums.EstadoLiga;
import com.ligarecord.repository.LigaLogoRepository;
import com.ligarecord.repository.LigaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Épocas: acabar uma liga e continuá-la noutra, com as mesmas equipas.
 *
 * <p>Cada época é uma liga normal. A anterior fica terminada tal como estava,
 * com a classificação, as jornadas e as dívidas por receber (que continuam a
 * poder ser marcadas como pagas, como em qualquer liga terminada). A seguinte
 * começa do zero, com as equipas escolhidas, os mesmos treinadores (e as
 * contas deles), a regra de dívida, os dados de pagamento, o logo e o link
 * público. As duas ficam ligadas, e é isso que dá o histórico.
 *
 * <p>Não se mexe em nada do que calcula classificações e dívidas: uma época
 * nova é só uma liga nova, e uma antiga é só uma liga terminada.
 */
@Service
public class EpocaService {

    /** Um travão contra uma cadeia estragada: nenhuma liga vai ter tantas épocas. */
    private static final int MAXIMO_DE_EPOCAS = 500;

    /** O resumo de uma época, para o histórico. */
    public record Epoca(UUID ligaId, String nome, int numero, String estado, boolean atual,
                        Instant criadaEm, Instant terminadaEm, int jornadas, int equipas,
                        String primeiro, String ultimo, BigDecimal porReceber) {
    }

    private final LigaService ligaService;
    private final LigaRepository ligaRepository;
    private final LigaLogoRepository logos;
    private final RegraDividaService regraDividaService;
    private final ClassificacaoService classificacaoService;
    private final DividaService dividaService;

    public EpocaService(LigaService ligaService, LigaRepository ligaRepository, LigaLogoRepository logos,
                        RegraDividaService regraDividaService, ClassificacaoService classificacaoService,
                        DividaService dividaService) {
        this.ligaService = ligaService;
        this.ligaRepository = ligaRepository;
        this.logos = logos;
        this.regraDividaService = regraDividaService;
        this.classificacaoService = classificacaoService;
        this.dividaService = dividaService;
    }

    /**
     * Termina esta época (se ainda não estava) e começa a seguinte.
     *
     * @param nome            o nome da época nova; vazio fica o mesmo
     * @param equipaIds       as equipas que continuam; só podem ser equipas ativas desta liga
     * @param cobrarInscricao se a inscrição da regra é cobrada outra vez a cada equipa
     */
    @Transactional
    public Liga novaEpoca(Liga atual, String nome, List<UUID> equipaIds, boolean cobrarInscricao) {
        if (atual.getLigaSeguinteId() != null) {
            throw new IllegalStateException("Esta época já continua noutra. Começa a nova a partir da mais recente.");
        }
        List<Equipa> continuam = equipasQueContinuam(atual, equipaIds);

        String nomeNovo = nome == null || nome.isBlank() ? atual.getNome() : nome;
        Liga nova = ligaService.criarLiga(atual.getGestor(), nomeNovo, atual.getMaxEquipas());
        nova.setPontosTreinoContam(atual.isPontosTreinoContam());
        nova.setAvisosEmail(atual.isAvisosEmail());
        nova.setZonaJantar(atual.getZonaJantar());
        nova.setJornadasOficiais(atual.getJornadasOficiais());
        nova.definirPagamento(atual.getPagamentoIban(), atual.getPagamentoMbway(), atual.getPagamentoNota());
        if (atual.temLogo()) {
            logos.buscar(atual.getId()).ifPresent(dados -> {
                logos.guardar(nova.getId(), dados);
                nova.setLogoTipo(atual.getLogoTipo());
            });
        }

        // A inscrição é cobrada ao inscrever a equipa, se já houver regra. Por
        // isso a ordem decide: regra antes das equipas cobra, depois não cobra.
        Optional<RegraDivida> regra = regraDividaService.buscarPorLiga(atual);
        if (cobrarInscricao) {
            regra.ifPresent(r -> copiarRegra(r, nova));
        }
        for (Equipa antiga : continuam) {
            Treinador treinador = new Treinador(UUID.randomUUID(), antiga.getTreinador().getNome());
            treinador.setEmail(antiga.getTreinador().getEmail());
            treinador.setConta(antiga.getTreinador().getConta());
            ligaService.adicionarEquipa(nova, new Equipa(UUID.randomUUID(), antiga.getNome(), treinador, null,
                    EstadoEquipa.ATIVA));
        }
        if (!cobrarInscricao) {
            regra.ifPresent(r -> copiarRegra(r, nova));
        }

        if (atual.getEstado() == EstadoLiga.ATIVA) {
            atual.setEstado(EstadoLiga.DESATIVADA);
            atual.setTerminadaEm(Instant.now());
        }
        atual.setLigaSeguinteId(nova.getId());
        nova.setLigaAnteriorId(atual.getId());

        // O link público passa para a época nova: quem o tem quer ver a
        // classificação de agora. Tirá-lo da antiga e gravar antes de o dar à
        // nova, por causa da unicidade do código.
        String codigo = atual.getCodigoPublico();
        atual.setCodigoPublico(null);
        ligaRepository.guardarLiga(atual);
        ligaRepository.gravarJa();
        nova.setCodigoPublico(codigo);
        return ligaRepository.guardarLiga(nova);
    }

    /** Todas as épocas da liga, da primeira à mais recente. Só as do mesmo gestor. */
    @Transactional(readOnly = true)
    public List<Epoca> epocas(Liga liga) {
        UUID gestorId = liga.getGestor().getId();
        List<Liga> cadeia = new ArrayList<>();
        Set<UUID> vistas = new HashSet<>();
        cadeia.add(liga);
        vistas.add(liga.getId());

        Liga antes = liga;
        while (antes.getLigaAnteriorId() != null && cadeia.size() < MAXIMO_DE_EPOCAS) {
            Optional<Liga> anterior = ligaRepository.buscarPorIdEGestor(antes.getLigaAnteriorId(), gestorId);
            if (anterior.isEmpty() || !vistas.add(anterior.get().getId())) {
                break;
            }
            antes = anterior.get();
            cadeia.add(0, antes);
        }
        Liga depois = liga;
        while (depois.getLigaSeguinteId() != null && cadeia.size() < MAXIMO_DE_EPOCAS) {
            Optional<Liga> seguinte = ligaRepository.buscarPorIdEGestor(depois.getLigaSeguinteId(), gestorId);
            if (seguinte.isEmpty() || !vistas.add(seguinte.get().getId())) {
                break;
            }
            depois = seguinte.get();
            cadeia.add(depois);
        }

        List<Epoca> epocas = new ArrayList<>();
        for (int i = 0; i < cadeia.size(); i++) {
            epocas.add(resumo(cadeia.get(i), i + 1));
        }
        Collections.reverse(epocas);
        return epocas;
    }

    private Epoca resumo(Liga liga, int numero) {
        List<ClassificacaoGeral> tabela = liga.getJornadas().isEmpty()
                ? List.of() : classificacaoService.calcularClassificacao(liga);
        String primeiro = tabela.isEmpty() ? null : tabela.getFirst().getEquipa().getNome();
        String ultimo = tabela.size() < 2 ? null : tabela.getLast().getEquipa().getNome();
        return new Epoca(liga.getId(), liga.getNome(), numero, liga.getEstado().name(),
                liga.getLigaSeguinteId() == null, liga.getCriadaEm(), liga.getTerminadaEm(),
                liga.getJornadas().size(), liga.getEquipas().size(), primeiro, ultimo,
                dividaService.calcularPoteDaLiga(liga).porPagar());
    }

    private static List<Equipa> equipasQueContinuam(Liga atual, List<UUID> equipaIds) {
        List<Equipa> ativas = atual.getEquipas().stream()
                .filter(equipa -> equipa.getEstado() == EstadoEquipa.ATIVA)
                .toList();
        if (equipaIds == null) {
            return ativas;
        }
        Set<UUID> pedidas = new HashSet<>(equipaIds);
        if (pedidas.size() != equipaIds.size()) {
            throw new IllegalArgumentException("Uma equipa aparece duas vezes.");
        }
        List<Equipa> escolhidas = ativas.stream().filter(equipa -> pedidas.contains(equipa.getId())).toList();
        if (escolhidas.size() != pedidas.size()) {
            throw new IllegalArgumentException("Só continuam equipas ativas desta liga.");
        }
        return escolhidas;
    }

    private void copiarRegra(RegraDivida r, Liga nova) {
        List<BigDecimal> tabela = r.getTabela().stream().map(EscalaValor::getValor).toList();
        List<RegraDivida.CobrancaPedida> cobrancas = r.getCobrancas().stream()
                .map(c -> new RegraDivida.CobrancaPedida(c.getNome(), c.getJornadaOficial(),
                        c.getTabela().stream().map(CobrancaValor::getValor).toList()))
                .toList();
        regraDividaService.definir(nova, r.getValorInscricao(), r.getValorInicial(), r.getIncremento(),
                r.getEquipasPorEscalao(), r.getValorMaximo(), r.getJornadasPorBloco(), r.getEscala(),
                r.getEscala() == EscalaDivida.TABELA ? tabela : null, r.isCobraTreino(), cobrancas,
                r.getValorUltimoManual());
    }
}
