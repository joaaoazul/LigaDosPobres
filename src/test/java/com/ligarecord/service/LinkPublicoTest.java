package com.ligarecord.service;

import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.Gestor;
import com.ligarecord.domain.Jornada;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.Treinador;
import com.ligarecord.domain.enums.EstadoEquipa;
import com.ligarecord.domain.enums.EstadoLiga;
import com.ligarecord.repository.DividaRepositoryImpl;
import com.ligarecord.repository.JornadaRepositoryImpl;
import com.ligarecord.repository.LigaRepositoryImpl;
import com.ligarecord.repository.RegraDividaRepositoryImpl;
import com.ligarecord.web.dto.LigaPublicaDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LinkPublicoTest {

    private LigaRepositoryImpl ligaRepository;
    private LinkPublicoService linkPublico;
    private JornadaService jornadaService;
    private Liga liga;
    private Equipa alfa;
    private Equipa beta;

    @BeforeEach
    void setUp() {
        ligaRepository = new LigaRepositoryImpl();
        linkPublico = new LinkPublicoService(ligaRepository);
        DividaService dividaService = new DividaService(new DividaRepositoryImpl(), new ClassificacaoService());
        jornadaService = new JornadaService(new JornadaRepositoryImpl(),
                new RegraDividaService(new RegraDividaRepositoryImpl()),
                new CobrancaPeriodoService(new ClassificacaoService(), dividaService), dividaService);

        liga = new Liga(UUID.randomUUID(), "Liga do Bairro", 10, EstadoLiga.ATIVA,
                new Gestor(UUID.randomUUID(), "gestora@exemplo.pt", "hash", "Marta"));
        ligaRepository.guardarLiga(liga);
        alfa = equipa("Alfa");
        beta = equipa("Beta");
    }

    private Equipa equipa(String nome) {
        Equipa equipa = new Equipa(UUID.randomUUID(), nome, new Treinador(UUID.randomUUID(), "Pessoa Real " + nome),
                liga, EstadoEquipa.ATIVA);
        liga.adicionarEquipa(equipa);
        return equipa;
    }

    private Jornada jogar(int pontosAlfa, int pontosBeta, boolean fechar) {
        Jornada jornada = jornadaService.abrirJornada(liga);
        jornadaService.inserirResultado(jornada, alfa, pontosAlfa);
        jornadaService.inserirResultado(jornada, beta, pontosBeta);
        if (fechar) {
            jornadaService.fecharJornada(jornada);
        }
        return jornada;
    }

    @Test
    void ligaComecaSemLink() {
        assertNull(liga.getCodigoPublico());
    }

    @Test
    void gerarDaUmCodigoQueEncontraALiga() {
        String codigo = linkPublico.gerar(liga);

        assertTrue(codigo.length() >= 32, codigo);
        assertTrue(codigo.matches("[A-Za-z0-9_-]+"), "tem de caber num endereço sem ser codificado: " + codigo);
        assertEquals(liga, linkPublico.buscar(codigo).orElseThrow());
    }

    @Test
    void gerarOutraVezMataOAntigo() {
        String antigo = linkPublico.gerar(liga);
        String novo = linkPublico.gerar(liga);

        assertNotEquals(antigo, novo);
        assertTrue(linkPublico.buscar(antigo).isEmpty());
        assertTrue(linkPublico.buscar(novo).isPresent());
    }

    @Test
    void desligarMataOLink() {
        String codigo = linkPublico.gerar(liga);
        linkPublico.desligar(liga);

        assertTrue(linkPublico.buscar(codigo).isEmpty());
        assertNull(liga.getCodigoPublico());
    }

    @Test
    void codigosMalFormadosNaoEncontramNada() {
        linkPublico.gerar(liga);
        for (String mau : new String[]{null, "", "curto", "a".repeat(65), "../../etc/passwd-aaaaaaaaaaaaaa",
                "abc def ghi jkl mno pqr stu"}) {
            assertTrue(linkPublico.buscar(mau).isEmpty(), String.valueOf(mau));
        }
    }

    @Test
    void soJornadasFechadasEMaisRecenteEmPrimeiro() {
        jogar(10, 5, true);
        jogar(3, 8, true);
        jogar(99, 0, false); // aberta: não se publica

        LigaPublicaDto dto = LigaPublicaDto.de(liga, new ClassificacaoService().calcularClassificacaoFechada(liga),
                new ClassificacaoService().movimentoDaUltimaJornada(liga));

        // Os 99 da jornada aberta não contam: Alfa fica com 10 + 3.
        assertEquals(13, dto.classificacao().stream().filter(l -> l.equipa().equals("Alfa")).findFirst()
                .orElseThrow().pontos());
        assertEquals(List.of(2, 1), dto.jornadas().stream().map(LigaPublicaDto.JornadaPublica::numero).toList());
        assertEquals("Beta", dto.jornadas().get(0).resultados().get(0).equipa());
        assertEquals(1, dto.jornadas().get(0).resultados().get(0).posicao());
        assertEquals(2, dto.classificacao().size());
        assertFalse(dto.terminada());
    }

    @Test
    void desistenteVemMarcada() {
        jogar(10, 5, true);
        beta.setEstado(EstadoEquipa.DESISTENTE);

        LigaPublicaDto dto = LigaPublicaDto.de(liga, new ClassificacaoService().calcularClassificacao(liga),
                new ClassificacaoService().movimentoDaUltimaJornada(liga));

        LigaPublicaDto.Linha linhaBeta = dto.classificacao().stream()
                .filter(l -> l.equipa().equals("Beta")).findFirst().orElseThrow();
        assertTrue(linhaBeta.desistente());
    }

    /**
     * O que vai para a página pública é escolhido campo a campo. Se alguém
     * acrescentar um campo a estes records, este teste obriga a pensar se ele
     * pode andar por grupos de WhatsApp.
     */
    @Test
    void dtoPublicoSoTemCamposConhecidos() {
        // zonaJantar e, nas linhas, ultima e variacao: a barra do jantar e a
        // seta, que todos veem na liga. Pontos e lugares, nada de pessoas.
        assertEquals(Set.of("nome", "terminada", "temLogo", "zonaJantar", "classificacao", "jornadas"),
                campos(LigaPublicaDto.class));
        assertEquals(Set.of("posicao", "equipa", "pontos", "desistente", "ultima", "variacao"), campos(LigaPublicaDto.Linha.class));
        assertEquals(Set.of("numero", "treino", "corrigida", "resultados"),
                campos(LigaPublicaDto.JornadaPublica.class));
        assertEquals(Set.of("posicao", "equipa", "pontuacao"), campos(LigaPublicaDto.Resultado.class));
    }

    @Test
    void nomeDoTreinadorNaoSaiEmLadoNenhum() {
        jogar(10, 5, true);
        LigaPublicaDto dto = LigaPublicaDto.de(liga, new ClassificacaoService().calcularClassificacao(liga),
                new ClassificacaoService().movimentoDaUltimaJornada(liga));

        assertFalse(dto.toString().contains("Pessoa Real"), dto.toString());
        assertFalse(dto.toString().contains("gestora@"), dto.toString());
    }

    private static Set<String> campos(Class<?> record) {
        return Stream.of(record.getRecordComponents()).map(RecordComponent::getName).collect(Collectors.toSet());
    }
}
