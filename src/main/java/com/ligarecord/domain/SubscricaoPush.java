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
 * Um aparelho onde uma conta ligou as notificações push: o endereço do serviço
 * de push e as duas chaves com que o browser decifra o que lá chega.
 */
@Entity
@Table(name = "subscricao_push")
public class SubscricaoPush extends EntidadeBase {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "gestor_id", nullable = false)
    private Gestor gestor;

    @Column(nullable = false, unique = true)
    private String endpoint;

    @Column(nullable = false)
    private String p256dh;

    @Column(nullable = false)
    private String auth;

    @Column(name = "criada_em", nullable = false)
    private Instant criadaEm;

    protected SubscricaoPush() {
        // exigido pelo Hibernate
    }

    public SubscricaoPush(UUID id, Gestor gestor, String endpoint, String p256dh, String auth) {
        this.id = id;
        this.gestor = gestor;
        this.endpoint = endpoint;
        this.p256dh = p256dh;
        this.auth = auth;
        this.criadaEm = Instant.now();
    }

    /** O mesmo aparelho, outra vez ligado: fica com a conta e as chaves de agora. */
    public void renovar(Gestor gestor, String p256dh, String auth) {
        this.gestor = gestor;
        this.p256dh = p256dh;
        this.auth = auth;
        this.criadaEm = Instant.now();
    }

    @Override
    public UUID getId() {
        return id;
    }

    public Gestor getGestor() {
        return gestor;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public String getP256dh() {
        return p256dh;
    }

    public String getAuth() {
        return auth;
    }

    public Instant getCriadaEm() {
        return criadaEm;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof SubscricaoPush outra)) return false;
        return id != null && id.equals(outra.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    /** O endpoint identifica o aparelho: não vai para logs. */
    @Override
    public String toString() {
        return "SubscricaoPush{id=" + id + "}";
    }
}
