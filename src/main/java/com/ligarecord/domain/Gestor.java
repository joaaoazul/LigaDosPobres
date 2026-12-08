package com.ligarecord.domain;

import com.ligarecord.domain.enums.PapelGestor;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Quem entra na aplicação e administra ligas. Distinto de {@link Treinador}:
 * um treinador é alguém que joga, um gestor é alguém que tem credenciais.
 * Um gestor pode gerir várias ligas; cada liga tem um gestor.
 */
@Entity
@Table(name = "gestor")
public class Gestor extends EntidadeBase {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private String email;

    /** Hash BCrypt. A password em claro nunca é guardada nem registada em log. */
    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(nullable = false)
    private String nome;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PapelGestor papel;

    /** Uma conta desativada não entra e não é apagada, para não levar as ligas atrás. */
    @Column(nullable = false)
    private boolean ativo;

    /**
     * Só uma conta com isto a {@code true} cria (e portanto gere) as suas
     * próprias ligas. Por omissão {@code true} — o caminho normal de convite
     * de gestor. {@link com.ligarecord.service.TreinadorContaService#registar}
     * põe-o a {@code false} explicitamente: quem só foi convidado para
     * treinar uma equipa não fica, de brinde, a poder criar ligas próprias.
     */
    @Column(name = "pode_criar_ligas", nullable = false)
    private boolean podeCriarLigas = true;

    /**
     * Se esta conta recebe os avisos de dívida por email das ligas onde
     * treina. Ligado por omissão; a própria pessoa desliga-o na página da
     * conta, e um gestor nunca o consegue ligar por ela.
     */
    @Column(name = "recebe_avisos", nullable = false)
    private boolean recebeAvisos = true;

    /**
     * Momento a partir do qual uma sessão desta conta é aceite. Sessões abertas
     * antes disto deixam de servir.
     *
     * <p>Existe porque mudar a password não chegava para expulsar ninguém: a
     * sessão vive do lado do servidor e não sabe nada da password, por isso
     * quem já lá estivesse dentro continuava lá. Numa recuperação de password
     * isso é o pior caso possível, porque a razão para a recuperar costuma ser
     * precisamente haver alguém que não devia estar na conta.
     *
     * <p>Fica a {@code null} até à primeira mudança de password: uma conta que
     * nunca a mudou não tem nenhuma sessão a invalidar.
     */
    @Column(name = "sessoes_validas_desde")
    private Instant sessoesValidasDesde;

    /** Dias de teste gratuito a contar de {@link #criadoEm}, para quem nunca teve uma licença autorizada. */
    public static final int DIAS_TRIAL = 30;

    /**
     * Até quando esta conta pode usar a aplicação. {@code null} enquanto o
     * admin nunca autorizou nada, e nesse caso vale o teste gratuito de
     * {@link #DIAS_TRIAL} dias a contar de {@link #criadoEm} — ver
     * {@link #licencaExpiraEm()}.
     *
     * <p>Só interessa a contas com {@link #podeCriarLigas}: um admin ou um
     * treinador só-convidado nunca ficam bloqueados por isto, tal como já
     * acontecia com {@code podeCriarLigas} — ver {@link #licencaAtiva()}.
     */
    @Column(name = "licenca_valida_ate")
    private Instant licencaValidaAte;

    /**
     * Quando a conta confirmou que o email é dela, pelo link que lá recebeu.
     * Nulo até lá, e volta a nulo sempre que o email muda.
     */
    @Column(name = "email_verificado_em")
    private Instant emailVerificadoEm;

    public boolean isRecebeAvisos() {
        return recebeAvisos;
    }

    public void setRecebeAvisos(boolean recebeAvisos) {
        this.recebeAvisos = recebeAvisos;
    }

    protected Gestor() {
        // exigido pelo Hibernate
    }

    public Gestor(UUID id, String email, String passwordHash, String nome) {
        this(id, email, passwordHash, nome, PapelGestor.GESTOR);
    }

    public Gestor(UUID id, String email, String passwordHash, String nome, PapelGestor papel) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.nome = nome;
        this.criadoEm = Instant.now();
        this.papel = papel;
        this.ativo = true;
    }

    @Override
    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public boolean isEmailVerificado() {
        return emailVerificadoEm != null;
    }

    public Instant getEmailVerificadoEm() {
        return emailVerificadoEm;
    }

    public void marcarEmailVerificado() {
        this.emailVerificadoEm = Instant.now();
    }

    /**
     * Troca o email. O novo ainda não foi confirmado por ninguém, por isso a
     * confirmação do antigo não passa para ele.
     */
    public void mudarEmail(String novo) {
        this.email = novo;
        this.emailVerificadoEm = null;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public Instant getCriadoEm() {
        return criadoEm;
    }

    public PapelGestor getPapel() {
        return papel;
    }

    public void setPapel(PapelGestor papel) {
        this.papel = papel;
    }

    public boolean isAdmin() {
        return papel == PapelGestor.ADMIN;
    }

    public boolean isAtivo() {
        return ativo;
    }

    public void setAtivo(boolean ativo) {
        this.ativo = ativo;
    }

    public boolean isPodeCriarLigas() {
        return podeCriarLigas;
    }

    public void setPodeCriarLigas(boolean podeCriarLigas) {
        this.podeCriarLigas = podeCriarLigas;
    }

    public Instant getSessoesValidasDesde() {
        return sessoesValidasDesde;
    }

    public Instant getLicencaValidaAte() {
        return licencaValidaAte;
    }

    /**
     * Autoriza (ou renova) a licença desta conta por {@code dias} a partir de
     * agora. {@code dias <= 0} equivale a revogar: a licença fica já
     * expirada, sem precisar de um método à parte para isso.
     */
    public void autorizarLicencaPor(int dias) {
        this.licencaValidaAte = Instant.now().plus(dias, ChronoUnit.DAYS);
    }

    /** Data a partir da qual esta conta deixa de poder usar a aplicação. */
    public Instant licencaExpiraEm() {
        return licencaValidaAte != null
                ? licencaValidaAte
                : criadoEm.plus(DIAS_TRIAL, ChronoUnit.DAYS);
    }

    /** {@code true} enquanto nenhuma licença tiver sido autorizada — o teste gratuito ainda não foi trocado por uma data explícita. */
    public boolean emTrial() {
        return licencaValidaAte == null;
    }

    /**
     * Se esta conta pode usar a aplicação agora. Só se aplica a quem cria
     * ligas: um admin, ou um treinador que só aceitou um convite e nunca
     * pagou nada, não ficam bloqueados por isto.
     */
    public boolean licencaAtiva() {
        return isAdmin() || !podeCriarLigas || Instant.now().isBefore(licencaExpiraEm());
    }

    /** Dias inteiros até a licença expirar, nunca negativo. Para mostrar uma contagem decrescente. */
    public long diasLicencaRestantes() {
        long dias = Instant.now().until(licencaExpiraEm(), ChronoUnit.DAYS);
        return Math.max(0, dias);
    }

    /**
     * Corta todas as sessões abertas desta conta. Chamado sempre que a password
     * muda, seja pelo próprio seja por recuperação.
     */
    public void invalidarSessoesAbertas() {
        this.sessoesValidasDesde = Instant.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Gestor outro)) return false;
        return id != null && id.equals(outro.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    /** Nunca incluir o hash nem o email completo em logs. */
    @Override
    public String toString() {
        return "Gestor{id=" + id + "}";
    }
}
