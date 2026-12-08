package com.ligarecord.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Uma correção feita a uma jornada já fechada: o que mudou, em texto, e quando.
 *
 * <p>Guarda-se como texto, e não como linhas estruturadas por equipa, porque
 * ninguém faz contas com isto: serve para ler. As contas (os acertos de
 * dinheiro) ficam na dívida de cada equipa, como blocos do tipo
 * {@link com.ligarecord.domain.enums.TipoBloco#ACERTO}.
 */
@Entity
@Table(name = "correcao_jornada")
public class CorrecaoJornada extends EntidadeBase {

    /** O mesmo limite da coluna: uma descrição maior é cortada, nunca rebenta o pedido. */
    public static final int MAXIMO_DESCRICAO = 4000;

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "jornada_id", nullable = false)
    private Jornada jornada;

    @Column(name = "feita_em", nullable = false)
    private Instant feitaEm;

    /** O que mudou nas pontuações: o que qualquer pessoa que vê a jornada pode ler. */
    @Column(nullable = false, length = MAXIMO_DESCRICAO)
    private String descricao;

    /**
     * Os acertos em euros e os avisos, ou nulo se não houve nenhum. Só para o
     * gestor: o treinador não vê valores de outras equipas em lado nenhum.
     */
    @Column(name = "detalhe_gestor", length = MAXIMO_DESCRICAO)
    private String detalheGestor;

    protected CorrecaoJornada() {
        // exigido pelo Hibernate
    }

    CorrecaoJornada(Jornada jornada, String descricao, String detalheGestor) {
        this.id = UUID.randomUUID();
        this.jornada = jornada;
        this.feitaEm = Instant.now();
        this.descricao = cortar(descricao);
        this.detalheGestor = detalheGestor == null || detalheGestor.isBlank() ? null : cortar(detalheGestor);
    }

    private static String cortar(String texto) {
        return texto.length() > MAXIMO_DESCRICAO ? texto.substring(0, MAXIMO_DESCRICAO - 1) + "…" : texto;
    }

    @Override
    public UUID getId() {
        return id;
    }

    public Jornada getJornada() {
        return jornada;
    }

    public Instant getFeitaEm() {
        return feitaEm;
    }

    public String getDescricao() {
        return descricao;
    }

    public String getDetalheGestor() {
        return detalheGestor;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof CorrecaoJornada outra)) return false;
        return id != null && id.equals(outra.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
