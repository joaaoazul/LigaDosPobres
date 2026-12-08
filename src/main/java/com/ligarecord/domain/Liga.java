package com.ligarecord.domain;

import com.ligarecord.domain.enums.EstadoLiga;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "liga")
public class Liga extends EntidadeBase {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String nome;

    @OneToMany(mappedBy = "liga", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("nome")
    private List<Equipa> equipas = new ArrayList<>();

    /**
     * {@code numJornada} reinicia em 1 quando as jornadas de treino terminam
     * e começam as oficiais, por isso esta ordem NÃO é a ordem cronológica
     * real assim que a liga tiver as duas — quem precisar dessa ordem (por
     * exemplo, para mostrar a lista de jornadas) tem de ordenar de novo com
     * {@link Jornada#ORDEM_CRONOLOGICA}, não confiar nesta coleção tal como
     * vem.
     */
    @OneToMany(mappedBy = "liga", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("numJornada")
    private List<Jornada> jornadas = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoLiga estado;

    @Column(name = "max_equipas", nullable = false)
    private int maxEquipas;

    /**
     * Tipo de conteúdo do logo desta liga (ex.: {@code image/png}), ou
     * {@code null} se a liga não tiver logo. Os bytes vivem na tabela
     * {@code liga_logo}, à parte, para não serem carregados em cada listagem.
     */
    @Column(name = "logo_tipo")
    private String logoTipo;

    /**
     * O gestor que criou e administra esta liga. Toda a autorização da aplicação
     * assenta neste campo.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "gestor_id", nullable = false)
    private Gestor gestor;

    /**
     * Há ligas em que as jornadas de treino são um aquecimento: quando as
     * oficiais começam, a tabela recomeça do zero. Nas ligas que já existiam os
     * pontos contam — o manual diz "para efeitos de dinheiro e de
     * classificação, as duas contam igual" — e é esse o valor por omissão.
     *
     * <p>Vive aqui e não na regra de dívida porque é do formato da prova, não
     * da cobrança: uma liga sem regra nenhuma continua a ter classificação.
     */
    @Column(name = "pontos_treino_contam", nullable = false)
    private boolean pontosTreinoContam = true;

    /**
     * Se os treinadores desta liga recebem um email quando um bloco de dívida
     * fecha. Desligado por omissão: são mensagens sobre dinheiro em nome do
     * gestor, e é ele que decide começar a mandá-las.
     */
    @Column(name = "avisos_email", nullable = false)
    private boolean avisosEmail = false;

    /**
     * Quantas equipas ficam por baixo da barra "Estes pagam o jantar todo",
     * no fundo da classificação: 3 por omissão, 2, ou 0 com a barra
     * desligada. Só desenho da tabela, não cobra nada a ninguém.
     */
    @Column(name = "zona_jantar", nullable = false)
    private int zonaJantar = 3;

    /**
     * Quantas jornadas oficiais tem a época, se o gestor o disser (1 a 100),
     * ou {@code null}. É o que diz quantas faltam: sem isso não há
     * probabilidade de pagar o jantar nem contas da salvação.
     */
    @Column(name = "jornadas_oficiais")
    private Integer jornadasOficiais;

    /**
     * O código do link público da classificação, ou {@code null} com o link
     * desligado. Ver {@link com.ligarecord.service.LinkPublicoService}.
     */
    @Column(name = "codigo_publico", unique = true)
    private String codigoPublico;

    /** Como pagar a esta liga: ver {@link com.ligarecord.service.DadosDePagamento}. */
    @Column(name = "pagamento_iban", length = 34)
    private String pagamentoIban;

    @Column(name = "pagamento_mbway", length = 20)
    private String pagamentoMbway;

    @Column(name = "pagamento_nota", length = 500)
    private String pagamentoNota;

    /** A época de que esta liga é a continuação, se for. Ver {@link com.ligarecord.service.EpocaService}. */
    @Column(name = "liga_anterior_id", unique = true)
    private UUID ligaAnteriorId;

    /** A época que continuou esta, se já houver. Uma liga com seguinte está arquivada. */
    @Column(name = "liga_seguinte_id", unique = true)
    private UUID ligaSeguinteId;

    /** Nula nas ligas criadas antes das épocas (V29). */
    @Column(name = "criada_em")
    private java.time.Instant criadaEm;

    @Column(name = "terminada_em")
    private java.time.Instant terminadaEm;

    /** O último "Lembrar quem deve" desta liga, para o travão de um por dia. */
    @Column(name = "ultimo_lembrete_em")
    private java.time.Instant ultimoLembreteEm;

    protected Liga() {
        // exigido pelo Hibernate
    }

    public Liga(UUID id, String nome, int maxEquipas, EstadoLiga estado, Gestor gestor){
        this.id = id;
        this.nome = nome;
        this.equipas = new ArrayList<>();
        this.jornadas = new ArrayList<>();
        this.maxEquipas = maxEquipas;
        this.estado = estado;
        this.gestor = gestor;
    }

    public UUID getLigaAnteriorId() {
        return ligaAnteriorId;
    }

    public void setLigaAnteriorId(UUID ligaAnteriorId) {
        this.ligaAnteriorId = ligaAnteriorId;
    }

    public UUID getLigaSeguinteId() {
        return ligaSeguinteId;
    }

    public void setLigaSeguinteId(UUID ligaSeguinteId) {
        this.ligaSeguinteId = ligaSeguinteId;
    }

    public java.time.Instant getCriadaEm() {
        return criadaEm;
    }

    public void setCriadaEm(java.time.Instant criadaEm) {
        this.criadaEm = criadaEm;
    }

    public java.time.Instant getTerminadaEm() {
        return terminadaEm;
    }

    public void setTerminadaEm(java.time.Instant terminadaEm) {
        this.terminadaEm = terminadaEm;
    }

    public String getPagamentoIban() {
        return pagamentoIban;
    }

    public String getPagamentoMbway() {
        return pagamentoMbway;
    }

    public String getPagamentoNota() {
        return pagamentoNota;
    }

    /** Já validados e normalizados: ver {@link com.ligarecord.service.DadosDePagamento}. */
    public void definirPagamento(String iban, String mbway, String nota) {
        this.pagamentoIban = iban;
        this.pagamentoMbway = mbway;
        this.pagamentoNota = nota;
    }

    public String getCodigoPublico() {
        return codigoPublico;
    }

    public void setCodigoPublico(String codigoPublico) {
        this.codigoPublico = codigoPublico;
    }

    public boolean isAvisosEmail() {
        return avisosEmail;
    }

    public void setAvisosEmail(boolean avisosEmail) {
        this.avisosEmail = avisosEmail;
    }

    public int getZonaJantar() {
        return zonaJantar;
    }

    public void setZonaJantar(int zonaJantar) {
        if (zonaJantar != 0 && zonaJantar != 2 && zonaJantar != 3) {
            throw new IllegalArgumentException(
                    "A zona do jantar leva 2 ou 3 equipas, ou 0 para a desligar.");
        }
        this.zonaJantar = zonaJantar;
    }

    public Integer getJornadasOficiais() {
        return jornadasOficiais;
    }

    public void setJornadasOficiais(Integer jornadasOficiais) {
        if (jornadasOficiais != null && (jornadasOficiais < 1 || jornadasOficiais > 100)) {
            throw new IllegalArgumentException("A época tem entre 1 e 100 jornadas oficiais.");
        }
        this.jornadasOficiais = jornadasOficiais;
    }

    public java.time.Instant getUltimoLembreteEm() {
        return ultimoLembreteEm;
    }

    public void setUltimoLembreteEm(java.time.Instant ultimoLembreteEm) {
        this.ultimoLembreteEm = ultimoLembreteEm;
    }

    public boolean isPontosTreinoContam() {
        return pontosTreinoContam;
    }

    public void setPontosTreinoContam(boolean pontosTreinoContam) {
        this.pontosTreinoContam = pontosTreinoContam;
    }

    @Override
    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public List<Equipa> getEquipas() {
        return equipas;
    }

    public void setEquipas(List<Equipa> equipas) {
        this.equipas = equipas;
    }

    public List<Jornada> getJornadas() {
        return jornadas;
    }

    public void setJornadas(List<Jornada> jornadas) {
        this.jornadas = jornadas;
    }

    public EstadoLiga getEstado() {
        return estado;
    }

    public void setEstado(EstadoLiga estado) {
        this.estado = estado;
    }

    public int getMaxEquipas() {
        return maxEquipas;
    }

    public void setMaxEquipas(int maxEquipas) {
        this.maxEquipas = maxEquipas;
    }

    public String getLogoTipo() {
        return logoTipo;
    }

    public void setLogoTipo(String logoTipo) {
        this.logoTipo = logoTipo;
    }

    public boolean temLogo() {
        return logoTipo != null;
    }

    public Gestor getGestor() {
        return gestor;
    }

    public void setGestor(Gestor gestor) {
        this.gestor = gestor;
    }

    public void adicionarEquipa(Equipa equipa){
        this.equipas.add(equipa);
    }

    public void adicionarJornada(Jornada jornada){
        this.jornadas.add(jornada);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Liga outra)) return false;
        return id != null && id.equals(outra.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
