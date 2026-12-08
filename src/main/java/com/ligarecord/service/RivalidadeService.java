package com.ligarecord.service;

import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.Jornada;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.ResultadoJornada;
import com.ligarecord.domain.enums.EstadoJornada;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Frente a frente: duas equipas da mesma liga comparadas jornada a jornada.
 *
 * <p>Em cada jornada fechada que conta para a tabela e em que as duas
 * jogaram, ganha o duelo quem fez mais pontos; pontos iguais são empate. É
 * uma leitura da tabela, não muda nada nela nem no dinheiro, e não se guarda.
 */
@Service
public class RivalidadeService {

    /** Uma jornada do duelo. {@code vencedor} é "A", "B" ou "E" (empate). */
    public record Duelo(String jornada, int pontosA, int pontosB, String vencedor) {
    }

    /** A maior vitória de um dos lados: em que jornada, e por quantos pontos. */
    public record MaiorVitoria(String jornada, int diferenca) {
    }

    /** A série de agora: quem está a ganhar os duelos seguidos, e quantos. Nula sem duelos ou num empate. */
    public record Serie(String quem, int jornadas) {
    }

    public record FrenteAFrente(String equipaA, String equipaB, int jornadas, int vitoriasA, int vitoriasB,
                                int empates, int pontosA, int pontosB, MaiorVitoria maiorVitoriaA,
                                MaiorVitoria maiorVitoriaB, Serie serie, List<Duelo> duelos) {
    }

    public FrenteAFrente frenteAFrente(Liga liga, Equipa a, Equipa b) {
        if (a == null || b == null) {
            throw new IllegalArgumentException("Escolhe as duas equipas.");
        }
        if (a.getId().equals(b.getId())) {
            throw new IllegalArgumentException("Escolhe duas equipas diferentes.");
        }
        List<Jornada> jornadas = liga.getJornadas().stream()
                .filter(j -> j.getEstadoJ() == EstadoJornada.FECHADA && ClassificacaoService.contaParaATabela(liga, j))
                .sorted(Jornada.ORDEM_CRONOLOGICA)
                .toList();

        List<Duelo> duelos = new ArrayList<>();
        int vitoriasA = 0, vitoriasB = 0, empates = 0, pontosA = 0, pontosB = 0;
        MaiorVitoria maiorA = null, maiorB = null;
        for (Jornada jornada : jornadas) {
            Optional<ResultadoJornada> deA = resultado(jornada, a);
            Optional<ResultadoJornada> deB = resultado(jornada, b);
            if (deA.isEmpty() || deB.isEmpty()) {
                continue;
            }
            int pa = deA.get().getPontuacao();
            int pb = deB.get().getPontuacao();
            String codigo = (jornada.iseTreino() ? "T" : "J") + jornada.getNumJornada();
            String vencedor = pa > pb ? "A" : pb > pa ? "B" : "E";
            duelos.add(new Duelo(codigo, pa, pb, vencedor));
            pontosA += pa;
            pontosB += pb;
            switch (vencedor) {
                case "A" -> {
                    vitoriasA++;
                    if (maiorA == null || pa - pb > maiorA.diferenca()) {
                        maiorA = new MaiorVitoria(codigo, pa - pb);
                    }
                }
                case "B" -> {
                    vitoriasB++;
                    if (maiorB == null || pb - pa > maiorB.diferenca()) {
                        maiorB = new MaiorVitoria(codigo, pb - pa);
                    }
                }
                default -> empates++;
            }
        }
        return new FrenteAFrente(a.getNome(), b.getNome(), duelos.size(), vitoriasA, vitoriasB, empates,
                pontosA, pontosB, maiorA, maiorB, serie(duelos), duelos);
    }

    private static Serie serie(List<Duelo> duelos) {
        if (duelos.isEmpty() || duelos.getLast().vencedor().equals("E")) {
            return null;
        }
        String quem = duelos.getLast().vencedor();
        int seguidas = 0;
        for (int i = duelos.size() - 1; i >= 0 && duelos.get(i).vencedor().equals(quem); i--) {
            seguidas++;
        }
        return new Serie(quem, seguidas);
    }

    private static Optional<ResultadoJornada> resultado(Jornada jornada, Equipa equipa) {
        return jornada.getResultadoJ().stream()
                .filter(r -> r.getEquipa().getId().equals(equipa.getId()))
                .findFirst();
    }
}
