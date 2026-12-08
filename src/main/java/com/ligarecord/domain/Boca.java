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

/** Uma boca: um comentário curto numa jornada fechada. Ver {@code BocasService}. */
@Entity
@Table(name = "boca")
public class Boca extends EntidadeBase {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "jornada_id", nullable = false)
    private Jornada jornada;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "autor_id", nullable = false)
    private Gestor autor;

    @Column(nullable = false, length = 280)
    private String texto;

    @Column(name = "criada_em", nullable = false)
    private Instant criadaEm;

    protected Boca() {
        // exigido pelo Hibernate
    }

    public Boca(UUID id, Jornada jornada, Gestor autor, String texto, Instant criadaEm) {
        this.id = id;
        this.jornada = jornada;
        this.autor = autor;
        this.texto = texto;
        this.criadaEm = criadaEm;
    }

    @Override
    public UUID getId() {
        return id;
    }

    public Jornada getJornada() {
        return jornada;
    }

    public Gestor getAutor() {
        return autor;
    }

    public String getTexto() {
        return texto;
    }

    public Instant getCriadaEm() {
        return criadaEm;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Boca outra)) return false;
        return id != null && id.equals(outra.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    /** O texto é de quem o escreveu: não vai para logs. */
    @Override
    public String toString() {
        return "Boca{id=" + id + "}";
    }
}
