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
 * Um link para confirmar o email de uma conta, de uso único.
 *
 * <p>Guarda o resumo do código, pela mesma razão do {@link PedidoRecuperacao}.
 * Guarda também o email para onde foi: quem corrige uma gralha no email recebe
 * um link novo, e o antigo, que foi para o endereço errado, deixa de servir
 * mesmo que ainda esteja dentro da validade.
 */
@Entity
@Table(name = "verificacao_email")
public class VerificacaoEmail extends EntidadeBase {

    @Id
    private UUID id;

    @Column(name = "codigo_hash", nullable = false, unique = true)
    private String codigoHash;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "gestor_id", nullable = false)
    private Gestor gestor;

    @Column(nullable = false)
    private String email;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Column(name = "expira_em", nullable = false)
    private Instant expiraEm;

    @Column(name = "usado_em")
    private Instant usadoEm;

    /** Se o email saiu mesmo. Só estes contam para o travão do reenvio. */
    @Column(nullable = false)
    private boolean enviada;

    protected VerificacaoEmail() {
        // exigido pelo Hibernate
    }

    public VerificacaoEmail(UUID id, String codigoHash, Gestor gestor, Instant expiraEm) {
        this.id = id;
        this.codigoHash = codigoHash;
        this.gestor = gestor;
        this.email = gestor.getEmail();
        this.criadoEm = Instant.now();
        this.expiraEm = expiraEm;
    }

    @Override
    public UUID getId() {
        return id;
    }

    public String getCodigoHash() {
        return codigoHash;
    }

    public Gestor getGestor() {
        return gestor;
    }

    public String getEmail() {
        return email;
    }

    public Instant getCriadoEm() {
        return criadoEm;
    }

    /** Por usar, dentro do prazo, e ainda para o email que a conta tem agora. */
    public boolean serveParaConfirmar() {
        return usadoEm == null
                && Instant.now().isBefore(expiraEm)
                && email.equals(gestor.getEmail());
    }

    public boolean isEnviada() {
        return enviada;
    }

    public void marcarEnviada() {
        this.enviada = true;
    }

    public void marcarUsado() {
        this.usadoEm = Instant.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof VerificacaoEmail outra)) return false;
        return id != null && id.equals(outra.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "VerificacaoEmail{id=" + id + "}";
    }
}
