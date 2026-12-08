package com.ligarecord.service;

import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.Jornada;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.ResultadoJornada;
import com.ligarecord.domain.enums.EstadoEquipa;
import com.ligarecord.domain.enums.EstadoJornada;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * As medalhas de uma equipa numa época (numa liga): conquistas calculadas a
 * partir das jornadas fechadas, sem nada guardado. Uma correção de jornada
 * pode dar ou tirar uma medalha, e está certo que assim seja: a medalha diz
 * o que a tabela diz.
 *
 * <p>Só entram as jornadas que contam para a tabela (as de treino só quando a
 * liga as conta), como na classificação. E nenhuma medalha fala de dinheiro:
 * as medalhas veem-se por qualquer treinador da liga, e quem paga ou deixa de
 * pagar é só entre a equipa e o gestor.
 */
@Service
public class MedalhasService {

    /** Uma medalha, conquistada ou ainda não. {@code detalhe} diz quando, ou quantas vezes. */
    public record Medalha(String codigo, String nome, String descricao, boolean conquistada,
                          boolean daVergonha, String detalhe) {
    }

    static final int SERIE_DE_VITORIAS = 3;
    static final int SERIE_NO_PODIO = 5;
    static final int SERIE_ACIMA_DA_MEDIA = 5;
    static final int LUGARES_DO_FOGUETE = 3;

    private final ClassificacaoService classificacaoService;

    public MedalhasService(ClassificacaoService classificacaoService) {
        this.classificacaoService = classificacaoService;
    }

    public List<Medalha> daEquipa(Liga liga, Equipa equipa) {
        List<ClassificacaoService.JornadaDaEquipa> epoca = classificacaoService.epocaDaEquipa(liga, equipa).stream()
                .filter(ClassificacaoService.JornadaDaEquipa::contaParaATabela)
                .toList();
        List<Medalha> medalhas = new ArrayList<>();

        // --- vencer jornadas ---
        List<String> vitorias = epoca.stream()
                .filter(j -> j.lugar() != null && j.lugar() == 1)
                .map(MedalhasService::codigo)
                .toList();
        medalhas.add(new Medalha("vencedor", "Vencedor de jornada", "Ganhar uma jornada.",
                !vitorias.isEmpty(), false,
                vitorias.isEmpty() ? null : vitorias.size() == 1 ? "Na " + vitorias.getFirst()
                        : vitorias.size() + " jornadas ganhas"));

        String serie = fimDaSerie(epoca, j -> j.lugar() != null && j.lugar() == 1, SERIE_DE_VITORIAS);
        medalhas.add(new Medalha("serie", "Em série",
                "Ganhar " + SERIE_DE_VITORIAS + " jornadas seguidas.", serie != null, false,
                serie == null ? null : "Até à " + serie));

        String podio = fimDaSerie(epoca, j -> j.lugar() != null && j.lugar() <= 3, SERIE_NO_PODIO);
        medalhas.add(new Medalha("podio", "Sempre no pódio",
                SERIE_NO_PODIO + " jornadas seguidas nos três primeiros.", podio != null, false,
                podio == null ? null : "Até à " + podio));

        String regular = fimDaSerie(epoca, j -> j.pontos() != null && j.pontos() > j.mediaDaLiga(),
                SERIE_ACIMA_DA_MEDIA);
        medalhas.add(new Medalha("regular", "Acima da média",
                SERIE_ACIMA_DA_MEDIA + " jornadas seguidas acima da média da liga.", regular != null, false,
                regular == null ? null : "Até à " + regular));

        // --- o recorde da época: a maior pontuação de qualquer equipa numa jornada ---
        int recorde = recordeDaEpoca(liga);
        String jornadaDoRecorde = epoca.stream()
                .filter(j -> recorde > 0 && j.pontos() != null && j.pontos() == recorde)
                .map(MedalhasService::codigo)
                .findFirst().orElse(null);
        medalhas.add(new Medalha("recorde", "Recorde da época",
                "A maior pontuação numa jornada, entre todas as equipas.", jornadaDoRecorde != null, false,
                jornadaDoRecorde == null ? null : recorde + " pontos na " + jornadaDoRecorde));

        // --- a geral ---
        String lider = epoca.stream()
                .filter(j -> j.geral() != null && j.geral() == 1)
                .map(MedalhasService::codigo)
                .findFirst().orElse(null);
        medalhas.add(new Medalha("lider", "Na frente", "Estar em 1.º na geral depois de uma jornada.",
                lider != null, false, lider == null ? null : "Desde a " + lider));

        String foguete = null;
        for (int i = 1; i < epoca.size() && foguete == null; i++) {
            Integer antes = epoca.get(i - 1).geral();
            Integer depois = epoca.get(i).geral();
            if (antes != null && depois != null && antes - depois >= LUGARES_DO_FOGUETE) {
                foguete = "Do " + antes + ".º ao " + depois + ".º na " + codigo(epoca.get(i));
            }
        }
        medalhas.add(new Medalha("foguete", "Foguete",
                "Subir " + LUGARES_DO_FOGUETE + " ou mais lugares na geral de uma só vez.", foguete != null, false,
                foguete));

        String fuga = fugaAoJantar(liga, epoca);
        medalhas.add(new Medalha("fuga", "Fuga ao jantar",
                "Estar na zona do jantar e sair dela.", fuga != null, false, fuga));

        // --- e a da vergonha, que numa liga destas também conta ---
        String ultimo = epoca.stream()
                .filter(j -> j.lugar() != null && j.equipasNaJornada() > 1 && j.lugar() == j.equipasNaJornada())
                .map(MedalhasService::codigo)
                .findFirst().orElse(null);
        medalhas.add(new Medalha("colher", "Colher de pau", "Ficar em último numa jornada.",
                ultimo != null, true, ultimo == null ? null : "Na " + ultimo));

        return medalhas;
    }

    /** "T4" ou "J4", como na página da equipa: os treinos e as oficiais numeram-se à parte. */
    static String codigo(ClassificacaoService.JornadaDaEquipa jornada) {
        return (jornada.treino() ? "T" : "J") + jornada.numero();
    }

    /** A jornada em que acaba a primeira série de {@code tamanho} seguidas que cumprem a condição. */
    private static String fimDaSerie(List<ClassificacaoService.JornadaDaEquipa> epoca,
                                      java.util.function.Predicate<ClassificacaoService.JornadaDaEquipa> condicao,
                                      int tamanho) {
        int seguidas = 0;
        for (ClassificacaoService.JornadaDaEquipa jornada : epoca) {
            seguidas = condicao.test(jornada) ? seguidas + 1 : 0;
            if (seguidas >= tamanho) {
                return codigo(jornada);
            }
        }
        return null;
    }

    private int recordeDaEpoca(Liga liga) {
        int recorde = 0;
        for (Jornada jornada : liga.getJornadas()) {
            if (jornada.getEstadoJ() != EstadoJornada.FECHADA || !ClassificacaoService.contaParaATabela(liga, jornada)) {
                continue;
            }
            for (ResultadoJornada resultado : jornada.getResultadoJ()) {
                recorde = Math.max(recorde, resultado.getPontuacao());
            }
        }
        return recorde;
    }

    /**
     * A zona do jantar são os últimos lugares da geral (2 ou 3, à escolha do
     * gestor). Só existe quando há equipas que cheguem para o pódio e para ela,
     * como a barra da classificação.
     */
    private static String fugaAoJantar(Liga liga, List<ClassificacaoService.JornadaDaEquipa> epoca) {
        int zona = liga.getZonaJantar();
        long ativas = liga.getEquipas().stream().filter(e -> e.getEstado() == EstadoEquipa.ATIVA).count();
        if (zona <= 0 || ativas < zona + 3) {
            return null;
        }
        long primeiroDaZona = ativas - zona + 1;
        boolean esteveNaZona = false;
        for (ClassificacaoService.JornadaDaEquipa jornada : epoca) {
            if (jornada.geral() == null) {
                continue;
            }
            if (jornada.geral() >= primeiroDaZona) {
                esteveNaZona = true;
            } else if (esteveNaZona) {
                return "Saiu na " + codigo(jornada);
            }
        }
        return null;
    }
}
