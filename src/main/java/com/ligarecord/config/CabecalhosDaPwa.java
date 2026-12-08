package com.ligarecord.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/**
 * O service worker e o manifest nunca ficam guardados pelo caminho.
 *
 * <p>O browser já vai buscar o {@code sw.js} sem olhar para a cache dele, mas a
 * Cloudflare guarda ficheiros {@code .js} por extensão: sem isto, depois de um
 * deploy podia continuar a servir o service worker antigo durante horas, e o
 * service worker antigo é quem decide o que cada telemóvel vê.
 */
@Component
public class CabecalhosDaPwa extends OncePerRequestFilter {

    private static final Set<String> SEMPRE_FRESCOS = Set.of("/sw.js", "/manifest.webmanifest");

    @Override
    protected boolean shouldNotFilter(HttpServletRequest pedido) {
        return !SEMPRE_FRESCOS.contains(pedido.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest pedido, HttpServletResponse resposta, FilterChain cadeia)
            throws ServletException, IOException {
        resposta.setHeader("Cache-Control", "no-cache");
        cadeia.doFilter(pedido, resposta);
    }
}
