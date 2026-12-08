package com.ligarecord.service;

import com.ligarecord.domain.BlocoDivida;
import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.Gestor;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.Treinador;
import com.ligarecord.domain.enums.EstadoEquipa;
import com.ligarecord.domain.enums.EstadoLiga;
import com.ligarecord.repository.DividaRepository;
import com.ligarecord.repository.DividaRepositoryImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** O "para tratar" do gestor: que equipas disseram que pagaram e ainda esperam por ele. */
class AvisosDePagamentoNaLigaTest {

    private DividaRepository dividaRepository;
    private DividaService dividaService;
    private Liga liga;
    private Equipa alfa;
    private Equipa beta;

    @BeforeEach
    void setUp() {
        dividaRepository = new DividaRepositoryImpl();
        dividaService = new DividaService(dividaRepository, new ClassificacaoService());
        Gestor gestor = new Gestor(UUID.randomUUID(), "gestor@teste.pt", "hash", "Gestor");
        liga = new Liga(UUID.randomUUID(), "Liga", 10, EstadoLiga.ATIVA, gestor);
        alfa = equipa("Alfa");
        beta = equipa("Beta");
    }

    private Equipa equipa(String nome) {
        Equipa equipa = new Equipa(UUID.randomUUID(), nome, new Treinador(UUID.randomUUID(), nome), liga,
                EstadoEquipa.ATIVA);
        liga.adicionarEquipa(equipa);
        return equipa;
    }

    @Test
    void semAvisosNaoHaNada() {
        dividaService.registarInscricao(alfa, new BigDecimal("10.00"));
        assertTrue(dividaService.avisosDePagamento(liga).isEmpty());
    }

    @Test
    void umaLinhaPorEquipaComASomaDoQueFoiAvisado() {
        dividaService.registarInscricao(alfa, new BigDecimal("10.00"));
        dividaService.registarBloco(alfa, new BigDecimal("2.50"));
        dividaService.registarInscricao(beta, new BigDecimal("10.00"));
        dividaService.avisarPagamento(dividaRepository.buscarPorEquipa(alfa).orElseThrow());

        List<DividaService.AvisoDePagamento> avisos = dividaService.avisosDePagamento(liga);

        assertEquals(1, avisos.size());
        assertEquals(alfa, avisos.get(0).equipa());
        assertEquals(new BigDecimal("12.50"), avisos.get(0).valor());
    }

    /** Depois de "Marcar pago" o bloco sai do aviso: já não há nada por tratar. */
    @Test
    void blocoJaPagoSaiDoAviso() {
        BlocoDivida inscricao = dividaService.registarInscricao(alfa, new BigDecimal("10.00"));
        dividaService.avisarPagamento(dividaRepository.buscarPorEquipa(alfa).orElseThrow());
        dividaService.resolverBloco(alfa, inscricao.getId());

        assertTrue(dividaService.avisosDePagamento(liga).isEmpty());
    }

    @Test
    void naoRecebiTiraOAviso() {
        BlocoDivida inscricao = dividaService.registarInscricao(alfa, new BigDecimal("10.00"));
        dividaService.avisarPagamento(dividaRepository.buscarPorEquipa(alfa).orElseThrow());
        dividaService.limparAvisoDePagamento(alfa, inscricao.getId());

        assertTrue(dividaService.avisosDePagamento(liga).isEmpty());
    }
}
