package com.ligarecord.service;

import com.ligarecord.domain.Boca;
import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.Gestor;
import com.ligarecord.domain.Jornada;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.ReacaoBoca;
import com.ligarecord.domain.enums.EstadoJornada;
import com.ligarecord.domain.enums.EstadoLiga;
import com.ligarecord.repository.BocaRepository;
import com.ligarecord.web.PedidosDemaisException;
import com.ligarecord.web.RecursoNaoEncontradoException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Bocas: comentários curtos numa jornada fechada, entre quem está na liga (o
 * gestor e os treinadores com conta ligada). Não aparecem no link público,
 * porque esse anda por grupos de WhatsApp com gente de fora.
 *
 * <p>Regras: só em jornadas fechadas; escrever e reagir só com a liga ativa
 * (numa terminada ficam para ler); apaga quem escreveu ou o gestor da liga;
 * no máximo {@value #BOCAS_POR_HORA} bocas por hora por conta.
 */
@Service
public class BocasService {

    public static final int MAXIMO_DE_CARACTERES = 280;
    public static final int BOCAS_POR_HORA = 20;

    /** O conjunto fixo de reações, pela ordem em que aparecem. O desenho de cada uma está no browser. */
    public static final List<String> REACOES = List.of("riso", "fogo", "palmas", "choro", "palhaco", "olhos");

    public record Reacao(String codigo, int total, boolean minha) {
    }

    public record BocaVista(UUID id, String autor, String papel, String texto, Instant criadaEm,
                            boolean minha, boolean podeApagar, List<Reacao> reacoes) {
    }

    public record Conversa(boolean podeEscrever, List<BocaVista> bocas) {
    }

    private final BocaRepository bocas;
    private final Clock relogio;

    @Autowired
    public BocasService(BocaRepository bocas) {
        this(bocas, Clock.systemUTC());
    }

    BocasService(BocaRepository bocas, Clock relogio) {
        this.bocas = bocas;
        this.relogio = relogio;
    }

    /** Se esta conta está na liga: é o gestor dela ou treina lá uma equipa. */
    public static boolean participa(Liga liga, Gestor conta) {
        return eGestor(liga, conta) || !equipasDe(liga, conta).isEmpty();
    }

    public Conversa conversa(Liga liga, UUID jornadaId, Gestor conta) {
        Jornada jornada = jornadaFechada(liga, jornadaId, conta);
        List<Boca> daJornada = bocas.listarDaJornada(jornada.getId());
        Map<UUID, List<ReacaoBoca>> reacoes = bocas.listarReacoes(daJornada.stream().map(Boca::getId).toList())
                .stream().collect(Collectors.groupingBy(r -> r.getBoca().getId()));
        return new Conversa(liga.getEstado() == EstadoLiga.ATIVA,
                daJornada.stream().map(b -> vista(liga, b, conta, reacoes.getOrDefault(b.getId(), List.of()))).toList());
    }

    public BocaVista escrever(Liga liga, UUID jornadaId, Gestor conta, String texto) {
        Jornada jornada = jornadaFechada(liga, jornadaId, conta);
        exigirAtiva(liga);
        String limpo = limpar(texto);
        Instant agora = relogio.instant();
        if (bocas.contarDoAutorDesde(conta.getId(), agora.minus(Duration.ofHours(1))) >= BOCAS_POR_HORA) {
            throw new PedidosDemaisException("Já mandaste muitas bocas na última hora. Respira e volta daqui a bocado.");
        }
        Boca boca = bocas.guardar(new Boca(UUID.randomUUID(), jornada, conta, limpo, agora));
        return vista(liga, boca, conta, List.of());
    }

    public void apagar(Liga liga, UUID bocaId, Gestor conta) {
        Boca boca = bocaDaLiga(liga, bocaId, conta);
        if (!boca.getAutor().getId().equals(conta.getId()) && !eGestor(liga, conta)) {
            throw new IllegalArgumentException("Só quem escreveu a boca, ou o gestor da liga, a pode apagar.");
        }
        bocas.apagar(boca);
    }

    /** Liga ou desliga uma reação desta conta; devolve as reações da boca como ficaram. */
    public List<Reacao> reagir(Liga liga, UUID bocaId, Gestor conta, String codigo) {
        if (!REACOES.contains(codigo)) {
            throw new IllegalArgumentException("Essa reação não existe.");
        }
        Boca boca = bocaDaLiga(liga, bocaId, conta);
        exigirAtiva(liga);
        bocas.buscarReacao(boca.getId(), conta.getId(), codigo).ifPresentOrElse(
                bocas::apagarReacao,
                () -> bocas.guardarReacao(new ReacaoBoca(UUID.randomUUID(), boca, conta, codigo)));
        return reacoes(bocas.listarReacoes(List.of(boca.getId())), conta);
    }

    /* ------------------------------------------------------------------ */

    private BocaVista vista(Liga liga, Boca boca, Gestor conta, List<ReacaoBoca> reacoes) {
        Gestor autor = boca.getAutor();
        boolean minha = autor.getId().equals(conta.getId());
        return new BocaVista(boca.getId(), autor.getNome(), papel(liga, autor), boca.getTexto(), boca.getCriadaEm(),
                minha, minha || eGestor(liga, conta), reacoes(reacoes, conta));
    }

    /** As equipas que a pessoa treina na liga, ou "Gestor". Quem já não está na liga fica sem papel. */
    private static String papel(Liga liga, Gestor autor) {
        List<String> equipas = equipasDe(liga, autor).stream().map(Equipa::getNome).toList();
        if (!equipas.isEmpty()) {
            return String.join(", ", equipas);
        }
        return eGestor(liga, autor) ? "Gestor" : null;
    }

    private static List<Reacao> reacoes(List<ReacaoBoca> reacoes, Gestor conta) {
        Map<String, int[]> contagem = new LinkedHashMap<>();
        Map<String, Boolean> minhas = new LinkedHashMap<>();
        for (ReacaoBoca r : reacoes) {
            contagem.computeIfAbsent(r.getCodigo(), c -> new int[1])[0]++;
            if (r.getAutor().getId().equals(conta.getId())) {
                minhas.put(r.getCodigo(), true);
            }
        }
        return REACOES.stream()
                .filter(contagem::containsKey)
                .map(c -> new Reacao(c, contagem.get(c)[0], minhas.getOrDefault(c, false)))
                .toList();
    }

    private Boca bocaDaLiga(Liga liga, UUID bocaId, Gestor conta) {
        exigirParticipante(liga, conta);
        return bocas.buscarPorId(bocaId)
                .filter(b -> b.getJornada().getLiga().getId().equals(liga.getId()))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Boca não encontrada."));
    }

    private static Jornada jornadaFechada(Liga liga, UUID jornadaId, Gestor conta) {
        exigirParticipante(liga, conta);
        Jornada jornada = liga.getJornadas().stream()
                .filter(j -> j.getId().equals(jornadaId))
                .findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Jornada não encontrada."));
        if (jornada.getEstadoJ() != EstadoJornada.FECHADA) {
            throw new IllegalStateException("As bocas abrem quando a jornada fechar.");
        }
        return jornada;
    }

    private static void exigirParticipante(Liga liga, Gestor conta) {
        if (!participa(liga, conta)) {
            throw new RecursoNaoEncontradoException("Liga não encontrada.");
        }
    }

    private static void exigirAtiva(Liga liga) {
        if (liga.getEstado() != EstadoLiga.ATIVA) {
            throw new IllegalStateException("A liga terminou: as bocas ficam para ler.");
        }
    }

    private static boolean eGestor(Liga liga, Gestor conta) {
        return liga.getGestor() != null && liga.getGestor().getId().equals(conta.getId());
    }

    private static List<Equipa> equipasDe(Liga liga, Gestor conta) {
        return liga.getEquipas().stream()
                .filter(e -> e.getTreinador() != null && e.getTreinador().getConta() != null
                        && e.getTreinador().getConta().getId().equals(conta.getId()))
                .toList();
    }

    /**
     * Sem caracteres de controlo (fica a mudança de linha), no máximo duas
     * linhas em branco seguidas, e entre 1 e {@value #MAXIMO_DE_CARACTERES}
     * caracteres contados como se veem (um emoji conta um).
     */
    static String limpar(String texto) {
        if (texto == null) {
            throw new IllegalArgumentException("Escreve alguma coisa.");
        }
        String limpo = texto.replace("\r\n", "\n")
                .replaceAll("[\\p{Cc}&&[^\\n]]", "")
                .replaceAll("[\\u200B\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069]", "")
                .replaceAll("\\n{3,}", "\n\n")
                .strip();
        if (limpo.isEmpty()) {
            throw new IllegalArgumentException("Escreve alguma coisa.");
        }
        if (limpo.codePointCount(0, limpo.length()) > MAXIMO_DE_CARACTERES) {
            throw new IllegalArgumentException("Uma boca tem no máximo " + MAXIMO_DE_CARACTERES + " caracteres.");
        }
        return limpo;
    }
}
