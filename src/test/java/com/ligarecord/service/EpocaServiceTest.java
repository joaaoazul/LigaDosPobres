package com.ligarecord.service;

import com.ligarecord.domain.CobrancaPeriodo;
import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.Gestor;
import com.ligarecord.domain.Jornada;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.RegraDivida;
import com.ligarecord.domain.Treinador;
import com.ligarecord.domain.enums.EscalaDivida;
import com.ligarecord.domain.enums.EstadoEquipa;
import com.ligarecord.domain.enums.EstadoLiga;
import com.ligarecord.repository.DividaRepositoryImpl;
import com.ligarecord.repository.EquipaRepositoryImpl;
import com.ligarecord.repository.JornadaRepositoryImpl;
import com.ligarecord.repository.LigaLogoRepository;
import com.ligarecord.repository.LigaRepositoryImpl;
import com.ligarecord.repository.RegraDividaRepositoryImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class EpocaServiceTest {

    private final Map<UUID, byte[]> logos = new HashMap<>();
    private LigaRepositoryImpl ligaRepository;
    private LigaService ligaService;
    private RegraDividaService regraDividaService;
    private DividaService dividaService;
    private JornadaService jornadaService;
    private EpocaService epocas;
    private Gestor gestor;
    private Gestor contaRui;
    private Liga liga;
    private Equipa alfa;
    private Equipa beta;
    private Equipa gama;

    @BeforeEach
    void setUp() {
        ligaRepository = new LigaRepositoryImpl();
        regraDividaService = new RegraDividaService(new RegraDividaRepositoryImpl());
        dividaService = new DividaService(new DividaRepositoryImpl(), new ClassificacaoService());
        ligaService = new LigaService(ligaRepository, new EquipaRepositoryImpl(), regraDividaService, dividaService);
        jornadaService = new JornadaService(new JornadaRepositoryImpl(), regraDividaService,
                new CobrancaPeriodoService(new ClassificacaoService(), dividaService), dividaService);
        LigaLogoRepository logoRepository = new LigaLogoRepository() {
            @Override
            public void guardar(UUID ligaId, byte[] dados) {
                logos.put(ligaId, dados);
            }

            @Override
            public Optional<byte[]> buscar(UUID ligaId) {
                return Optional.ofNullable(logos.get(ligaId));
            }

            @Override
            public void apagar(UUID ligaId) {
                logos.remove(ligaId);
            }
        };
        epocas = new EpocaService(ligaService, ligaRepository, logoRepository, regraDividaService,
                new ClassificacaoService(), dividaService);

        gestor = new Gestor(UUID.randomUUID(), "gestora@exemplo.pt", "hash", "Marta");
        contaRui = new Gestor(UUID.randomUUID(), "rui@exemplo.pt", "hash", "Rui");
        liga = ligaService.criarLiga(gestor, "Liga do Bairro", 10);
        alfa = equipa("Alfa", contaRui);
        beta = equipa("Beta", null);
        gama = equipa("Gama", null);
        ligaService.registarDesistencia(liga, gama);
    }

    private Equipa equipa(String nome, Gestor conta) {
        Treinador treinador = new Treinador(UUID.randomUUID(), "Treinador " + nome);
        treinador.setEmail(nome.toLowerCase() + "@exemplo.pt");
        treinador.setConta(conta);
        return ligaService.adicionarEquipa(liga,
                new Equipa(UUID.randomUUID(), nome, treinador, null, EstadoEquipa.ATIVA));
    }

    private static Equipa daNova(Liga nova, String nome) {
        return nova.getEquipas().stream().filter(e -> e.getNome().equals(nome)).findFirst().orElseThrow();
    }

    @Test
    void aNovaEpocaLevaAsEquipasAtivasComOsMesmosTreinadores() {
        Liga nova = epocas.novaEpoca(liga, "Liga do Bairro 2027", null, true);

        assertEquals("Liga do Bairro 2027", nova.getNome());
        assertEquals(EstadoLiga.ATIVA, nova.getEstado());
        assertEquals(List.of("Alfa", "Beta"), nova.getEquipas().stream().map(Equipa::getNome).toList());
        Equipa novaAlfa = daNova(nova, "Alfa");
        assertNotEquals(alfa.getId(), novaAlfa.getId(), "equipas novas: as antigas ficam com a época delas");
        assertNotSame(alfa.getTreinador(), novaAlfa.getTreinador());
        assertSame(contaRui, novaAlfa.getTreinador().getConta(), "o treinador continua a ver a equipa dele");
        assertEquals("alfa@exemplo.pt", novaAlfa.getTreinador().getEmail());
        assertTrue(nova.getJornadas().isEmpty());
    }

    @Test
    void aEpocaAnteriorFicaTerminadaELigadaASeguinte() {
        Liga nova = epocas.novaEpoca(liga, "", null, true);

        assertEquals("Liga do Bairro", nova.getNome(), "sem nome fica o mesmo");
        assertEquals(EstadoLiga.DESATIVADA, liga.getEstado());
        assertNotNull(liga.getTerminadaEm());
        assertEquals(nova.getId(), liga.getLigaSeguinteId());
        assertEquals(liga.getId(), nova.getLigaAnteriorId());
        assertNotNull(nova.getCriadaEm());
    }

    @Test
    void soSeContinuaAEpocaMaisRecente() {
        epocas.novaEpoca(liga, null, null, true);

        assertThrows(IllegalStateException.class, () -> epocas.novaEpoca(liga, null, null, true));
    }

    @Test
    void umaLigaJaTerminadaTambemContinua() {
        ligaService.terminarLiga(liga);
        var terminada = liga.getTerminadaEm();

        Liga nova = epocas.novaEpoca(liga, null, null, true);

        assertEquals(EstadoLiga.ATIVA, nova.getEstado());
        assertEquals(terminada, liga.getTerminadaEm(), "a data do fim não muda");
    }

    @Test
    void oGestorEscolheQuemContinua() {
        Liga nova = epocas.novaEpoca(liga, null, List.of(beta.getId()), true);

        assertEquals(List.of("Beta"), nova.getEquipas().stream().map(Equipa::getNome).toList());
    }

    @Test
    void naoContinuamDesistentesNemEquipasDeOutraLiga() {
        assertThrows(IllegalArgumentException.class,
                () -> epocas.novaEpoca(liga, null, List.of(gama.getId()), true));
        assertThrows(IllegalArgumentException.class,
                () -> epocas.novaEpoca(liga, null, List.of(UUID.randomUUID()), true));
        assertThrows(IllegalArgumentException.class,
                () -> epocas.novaEpoca(liga, null, List.of(alfa.getId(), alfa.getId()), true));
        assertNull(liga.getLigaSeguinteId(), "nada mudou");
        assertEquals(EstadoLiga.ATIVA, liga.getEstado());
    }

    @Test
    void copiaARegraComAsCobrancasPorFazer() {
        regraDividaService.definir(liga, new BigDecimal("5.00"), new BigDecimal("1.00"), new BigDecimal("0.50"),
                2, new BigDecimal("4.00"), 3, EscalaDivida.TABELA,
                List.of(new BigDecimal("0"), new BigDecimal("2"), new BigDecimal("3")), false,
                List.of(new RegraDivida.CobrancaPedida("Verão", 10, List.of(BigDecimal.ZERO, BigDecimal.TEN))),
                new BigDecimal("6"));
        regraDividaService.buscarPorLiga(liga).orElseThrow().getCobrancas().forEach(CobrancaPeriodo::marcarCobrada);

        Liga nova = epocas.novaEpoca(liga, null, null, true);

        RegraDivida regra = regraDividaService.buscarPorLiga(nova).orElseThrow();
        assertEquals(EscalaDivida.TABELA, regra.getEscala());
        assertEquals(3, regra.getTabela().size());
        assertFalse(regra.isCobraTreino());
        assertEquals(0, new BigDecimal("6").compareTo(regra.getValorUltimoManual()));
        assertEquals(3, regra.getJornadasPorBloco());
        assertEquals(1, regra.getCobrancas().size());
        assertEquals("Verão", regra.getCobrancas().getFirst().getNome());
        assertFalse(regra.getCobrancas().getFirst().estaCobrada(), "na época nova ainda está por fazer");
    }

    @Test
    void aInscricaoCobraSeOutraVezSoSeOGestorQuiser() {
        regraDividaService.definir(liga, new BigDecimal("5.00"), BigDecimal.ONE, BigDecimal.ZERO, 1, BigDecimal.ONE, 1);

        Liga comInscricao = epocas.novaEpoca(liga, null, null, true);
        assertEquals(0, new BigDecimal("10.00").compareTo(dividaService.calcularPoteDaLiga(comInscricao).porPagar()));

        Liga semInscricao = epocas.novaEpoca(comInscricao, null, null, false);
        assertEquals(0, BigDecimal.ZERO.compareTo(dividaService.calcularPoteDaLiga(semInscricao).porPagar()));
        assertTrue(regraDividaService.buscarPorLiga(semInscricao).isPresent(), "a regra vem na mesma");
    }

    @Test
    void asDividasFicamNaEpocaEmQueNasceram() {
        dividaService.registarBloco(alfa, new BigDecimal("3.00"));

        Liga nova = epocas.novaEpoca(liga, null, null, false);

        assertEquals(0, new BigDecimal("3.00").compareTo(dividaService.calcularPoteDaLiga(liga).porPagar()));
        assertEquals(0, BigDecimal.ZERO.compareTo(dividaService.calcularPoteDaLiga(nova).porPagar()));
        dividaService.resolverDivida(alfa);
        assertEquals(0, BigDecimal.ZERO.compareTo(dividaService.calcularPoteDaLiga(liga).porPagar()),
                "na época terminada ainda se marca o que foi pago");
    }

    @Test
    void levaOLinkPublicoOLogoEAsDefinicoes() {
        liga.setCodigoPublico("abc123");
        liga.setLogoTipo("image/png");
        logos.put(liga.getId(), new byte[]{1, 2, 3});
        liga.setZonaJantar(2);
        liga.setAvisosEmail(true);
        liga.setPontosTreinoContam(false);
        liga.definirPagamento("PT50000201231234567890154", "912345678", "Até ao fim do mês");

        Liga nova = epocas.novaEpoca(liga, null, null, true);

        assertEquals("abc123", nova.getCodigoPublico());
        assertNull(liga.getCodigoPublico());
        assertArrayEquals(new byte[]{1, 2, 3}, logos.get(nova.getId()));
        assertEquals("image/png", nova.getLogoTipo());
        assertEquals(2, nova.getZonaJantar());
        assertTrue(nova.isAvisosEmail());
        assertFalse(nova.isPontosTreinoContam());
        assertEquals("912345678", nova.getPagamentoMbway());
    }

    @Test
    void oHistoricoMostraTodasAsEpocasDaMaisRecenteParaAPrimeira() {
        Jornada jornada = jornadaService.abrirJornada(liga);
        jornadaService.inserirResultado(jornada, alfa, 1);
        jornadaService.inserirResultado(jornada, beta, 5);
        jornadaService.fecharJornada(jornada);
        dividaService.registarBloco(alfa, new BigDecimal("2.00"));
        Liga segunda = epocas.novaEpoca(liga, "Segunda", null, false);
        Liga terceira = epocas.novaEpoca(segunda, "Terceira", null, false);

        List<EpocaService.Epoca> historico = epocas.epocas(segunda);

        assertEquals(List.of("Terceira", "Segunda", "Liga do Bairro"),
                historico.stream().map(EpocaService.Epoca::nome).toList());
        assertEquals(List.of(3, 2, 1), historico.stream().map(EpocaService.Epoca::numero).toList());
        assertEquals(List.of(true, false, false), historico.stream().map(EpocaService.Epoca::atual).toList());
        EpocaService.Epoca primeira = historico.getLast();
        assertEquals("Beta", primeira.primeiro());
        assertEquals("Gama", primeira.ultimo(), "a desistente fica no fundo");
        assertEquals(1, primeira.jornadas());
        assertEquals(0, new BigDecimal("2.00").compareTo(primeira.porReceber()));
        assertNull(historico.getFirst().primeiro(), "sem jornadas ainda não há primeiro");
        assertEquals(historico, epocas.epocas(terceira));
    }

    @Test
    void oHistoricoNaoSaiDasLigasDoGestor() {
        Liga nova = epocas.novaEpoca(liga, null, null, true);
        Gestor outro = new Gestor(UUID.randomUUID(), "outro@exemplo.pt", "hash", "Outro");
        Liga alheia = ligaService.criarLiga(outro, "Alheia", 4);
        nova.setLigaSeguinteId(alheia.getId());

        assertEquals(2, epocas.epocas(liga).size());
    }
}
