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

/** Uma reação de uma pessoa a uma boca, de um conjunto fixo de códigos. */
@Entity
@Table(name = "reacao_boca")
public class ReacaoBoca extends EntidadeBase {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "boca_id", nullable = false)
    private Boca boca;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "autor_id", nullable = false)
    private Gestor autor;

    @Column(nullable = false, length = 16)
    private String codigo;

    @Column(name = "criada_em", nullable = false)
    private Instant criadaEm;

    protected ReacaoBoca() {
        // exigido pelo Hibernate
    }

    public ReacaoBoca(UUID id, Boca boca, Gestor autor, String codigo) {
        this.id = id;
        this.boca = boca;
        this.autor = autor;
        this.codigo = codigo;
        this.criadaEm = Instant.now();
    }

    @Override
    public UUID getId() {
        return id;
    }

    public Boca getBoca() {
        return boca;
    }

    public Gestor getAutor() {
        return autor;
    }

    public String getCodigo() {
        return codigo;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ReacaoBoca outra)) return false;
        return id != null && id.equals(outra.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
