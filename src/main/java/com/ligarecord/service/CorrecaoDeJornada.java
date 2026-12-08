package com.ligarecord.service;

import com.ligarecord.domain.CorrecaoJornada;
import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.Jornada;

import java.math.BigDecimal;
import java.util.List;

/**
 * O que saiu de corrigir uma jornada: a jornada já corrigida, os acertos de
 * dinheiro lançados por causa disso, e os avisos sobre o que a correção não
 * mexeu e talvez devesse (as cobranças de época já feitas).
 */
public record CorrecaoDeJornada(Jornada jornada,
                                CorrecaoJornada registo,
                                List<Acerto> acertos,
                                List<String> avisos) {

    /** Positivo: a equipa passa a dever mais. Negativo: fica com crédito. */
    public record Acerto(Equipa equipa, BigDecimal valor) {
    }
}
