package com.ligarecord.repository.jpa;

import com.ligarecord.domain.Convite;
import com.ligarecord.domain.ConviteTreinador;
import com.ligarecord.domain.Divida;
import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.Gestor;
import com.ligarecord.domain.Jornada;
import com.ligarecord.domain.Liga;
import com.ligarecord.domain.LigaLogo;
import com.ligarecord.domain.MensagemSuporte;
import com.ligarecord.domain.PedidoRecuperacao;
import com.ligarecord.domain.RegraDivida;
import com.ligarecord.domain.SubscricaoPush;
import com.ligarecord.domain.TentativaLoginFalhada;
import com.ligarecord.domain.VerificacaoEmail;
import com.ligarecord.domain.Treinador;
import com.ligarecord.domain.enums.EstadoDivida;
import com.ligarecord.repository.ConviteRepository;
import com.ligarecord.repository.ConviteTreinadorRepository;
import com.ligarecord.repository.DividaRepository;
import com.ligarecord.repository.EquipaRepository;
import com.ligarecord.repository.GestorRepository;
import com.ligarecord.repository.JornadaRepository;
import com.ligarecord.repository.LigaLogoRepository;
import com.ligarecord.repository.LigaRepository;
import com.ligarecord.repository.MensagemSuporteRepository;
import com.ligarecord.repository.PedidoRecuperacaoRepository;
import com.ligarecord.repository.RegraDividaRepository;
import com.ligarecord.repository.SubscricaoPushRepository;
import com.ligarecord.repository.TentativaLoginRepository;
import com.ligarecord.repository.TreinadorRepository;
import com.ligarecord.repository.VerificacaoEmailRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Adaptadores entre as interfaces de repositório do domínio e o Spring Data.
 * Os serviços continuam a depender só das interfaces do domínio; o Hibernate
 * fica deste lado da fronteira.
 */
public final class RepositoriosJpa {

    private RepositoriosJpa() {
    }

    @Repository
    public static class Ligas implements LigaRepository {

        private final LigaJpaRepository jpa;

        public Ligas(LigaJpaRepository jpa) {
            this.jpa = jpa;
        }

        @Override
        public Optional<Liga> buscarPorId(UUID id) {
            return jpa.findById(id);
        }

        @Override
        public Liga guardarLiga(Liga liga) {
            return jpa.save(liga);
        }

        @Override
        public List<Liga> listarLigas(Gestor gestor) {
            return jpa.findByGestorIdOrderByNome(gestor.getId());
        }

        @Override
        public Optional<Liga> buscarPorIdEGestor(UUID id, UUID gestorId) {
            return jpa.findByIdAndGestorId(id, gestorId);
        }

        @Override
        public Optional<Liga> buscarPorCodigoPublico(String codigo) {
            return jpa.findByCodigoPublico(codigo);
        }

        @Override
        public void gravarJa() {
            jpa.flush();
        }

        @Override
        public boolean reservarLembrete(Liga liga, java.time.Instant agora, java.time.Instant limite) {
            boolean reservou = jpa.reservarLembrete(liga.getId(), agora, limite) == 1;
            if (reservou) {
                // O update passou ao lado da entidade já carregada. Sem isto,
                // se alguma coisa mais tarde nesta transação gravasse a liga,
                // escrevia por cima a data antiga que ela tem em memória.
                liga.setUltimoLembreteEm(agora);
            }
            return reservou;
        }
    }

    @Repository
    public static class LogosDeLiga implements LigaLogoRepository {

        private final LigaLogoJpaRepository jpa;

        public LogosDeLiga(LigaLogoJpaRepository jpa) {
            this.jpa = jpa;
        }

        @Override
        public void guardar(UUID ligaId, byte[] dados) {
            jpa.guardar(ligaId, dados);
        }

        @Override
        public Optional<byte[]> buscar(UUID ligaId) {
            return jpa.findById(ligaId).map(LigaLogo::getDados);
        }

        @Override
        public void apagar(UUID ligaId) {
            // Apagar uma liga sem logo é inócuo: o delete não afecta linha nenhuma.
            jpa.apagarPorLiga(ligaId);
        }
    }

    @Repository
    public static class Equipas implements EquipaRepository {

        private final EquipaJpaRepository jpa;

        public Equipas(EquipaJpaRepository jpa) {
            this.jpa = jpa;
        }

        @Override
        public Equipa guardar(Equipa equipa) {
            return jpa.save(equipa);
        }

        @Override
        public List<Equipa> buscarPorTreinador(Treinador treinador) {
            return jpa.findByTreinador(treinador);
        }

        @Override
        public Optional<Equipa> buscarPorIdEGestor(UUID id, UUID gestorId) {
            return jpa.findByIdAndLigaGestorId(id, gestorId);
        }
    }

    @Repository
    public static class Jornadas implements JornadaRepository {

        private final JornadaJpaRepository jpa;

        public Jornadas(JornadaJpaRepository jpa) {
            this.jpa = jpa;
        }

        @Override
        public Jornada guardar(Jornada jornada) {
            return jpa.save(jornada);
        }

        @Override
        public Optional<Jornada> buscarPorId(UUID id) {
            return jpa.findById(id);
        }

        @Override
        public Optional<Jornada> buscarPorIdEGestor(UUID id, UUID gestorId) {
            return jpa.findByIdAndLigaGestorId(id, gestorId);
        }

        @Override
        public Optional<Jornada> trancarPorIdEGestor(UUID id, UUID gestorId) {
            return jpa.trancarPorIdEGestor(id, gestorId);
        }
    }

    @Repository
    public static class Gestores implements GestorRepository {

        private final GestorJpaRepository jpa;

        public Gestores(GestorJpaRepository jpa) {
            this.jpa = jpa;
        }

        @Override
        public Gestor guardar(Gestor gestor) {
            return jpa.save(gestor);
        }

        @Override
        public Optional<Gestor> buscarPorEmail(String email) {
            return jpa.findByEmailIgnoreCase(email);
        }

        @Override
        public Optional<Gestor> buscarPorId(UUID id) {
            return jpa.findById(id);
        }

        @Override
        public List<Gestor> listarTodos() {
            return jpa.findAllByOrderByCriadoEmAsc();
        }

        @Override
        public long contarAdminsAtivos() {
            return jpa.countByPapelAndAtivoTrue(com.ligarecord.domain.enums.PapelGestor.ADMIN);
        }
    }

    @Repository
    public static class Treinadores implements TreinadorRepository {

        private final TreinadorJpaRepository jpa;

        public Treinadores(TreinadorJpaRepository jpa) {
            this.jpa = jpa;
        }

        @Override
        public Treinador guardar(Treinador treinador) {
            return jpa.save(treinador);
        }

        @Override
        public List<Treinador> buscarPorConta(Gestor conta) {
            return jpa.findByContaId(conta.getId());
        }
    }

    @Repository
    public static class Dividas implements DividaRepository {

        private final DividaJpaRepository jpa;

        public Dividas(DividaJpaRepository jpa) {
            this.jpa = jpa;
        }

        @Override
        public Divida guardarDivida(Divida divida) {
            return jpa.save(divida);
        }

        @Override
        public Optional<Divida> buscarPorEquipa(Equipa equipa) {
            return jpa.findByEquipaId(equipa.getId());
        }

        @Override
        public Optional<Divida> buscarPorId(UUID id) {
            return jpa.findById(id);
        }

        @Override
        public List<UUID> avisarPagamento(Divida divida, java.time.Instant agora) {
            if (jpa.marcarPagamentoAvisado(divida.getId(), agora) == 0) {
                return List.of();
            }
            return jpa.blocosAvisadosEm(divida.getId(), agora);
        }

        @Override
        public List<Divida> listarDividas(Liga liga, EstadoDivida estadoDivida) {
            return jpa.findByEquipaLigaIdAndEstado(liga.getId(), estadoDivida);
        }

        @Override
        public List<Divida> listarPorLiga(Liga liga) {
            return jpa.findByEquipaLigaId(liga.getId());
        }

        @Override
        public List<Divida> buscarPorTreinador(Gestor conta) {
            return jpa.findByEquipaTreinadorContaIdOrderByEquipaLigaNomeAscEquipaNomeAsc(conta.getId());
        }
    }

    @Repository
    public static class RegrasDivida implements RegraDividaRepository {

        private final RegraDividaJpaRepository jpa;

        public RegrasDivida(RegraDividaJpaRepository jpa) {
            this.jpa = jpa;
        }

        @Override
        public RegraDivida guardar(RegraDivida regra) {
            return jpa.save(regra);
        }

        @Override
        public Optional<RegraDivida> buscarPorLiga(Liga liga) {
            return jpa.findByLigaId(liga.getId());
        }
    }

    @Repository
    public static class ConvitesTreinador implements ConviteTreinadorRepository {

        private final ConviteTreinadorJpaRepository jpa;

        public ConvitesTreinador(ConviteTreinadorJpaRepository jpa) {
            this.jpa = jpa;
        }

        @Override
        public ConviteTreinador guardar(ConviteTreinador convite) {
            return jpa.save(convite);
        }

        @Override
        public ConviteTreinador guardarJa(ConviteTreinador convite) {
            return jpa.saveAndFlush(convite);
        }

        @Override
        public Optional<ConviteTreinador> buscarPorCodigo(String codigo) {
            return jpa.findByCodigo(codigo);
        }

        @Override
        public Optional<ConviteTreinador> buscarPorId(UUID id) {
            return jpa.findWithDadosById(id);
        }

        @Override
        public Optional<ConviteTreinador> buscarPorIdEEquipa(UUID id, UUID equipaId) {
            return jpa.findByIdAndEquipaId(id, equipaId);
        }

        @Override
        public List<ConviteTreinador> listarPendentesPorTreinador(UUID treinadorId) {
            return jpa.findByTreinadorIdAndUsadoEmIsNullAndRevogadoEmIsNullOrderByCriadoEmDesc(treinadorId);
        }

        @Override
        public List<ConviteTreinador> listarPendentesPorLiga(UUID ligaId) {
            return jpa.findByEquipaLigaIdAndUsadoEmIsNullAndRevogadoEmIsNullOrderByCriadoEmDesc(ligaId);
        }
    }

    @Repository
    public static class Convites implements ConviteRepository {

        private final ConviteJpaRepository jpa;

        public Convites(ConviteJpaRepository jpa) {
            this.jpa = jpa;
        }

        @Override
        public Convite guardar(Convite convite) {
            return jpa.save(convite);
        }

        @Override
        public Optional<Convite> buscarPorCodigo(String codigo) {
            return jpa.findByCodigo(codigo);
        }

        @Override
        public Optional<Convite> buscarPorId(UUID id) {
            return jpa.findById(id);
        }

        @Override
        public List<Convite> listarTodos() {
            return jpa.findAllByOrderByCriadoEmDesc();
        }
    }

    @Repository
    public static class PedidosRecuperacao implements PedidoRecuperacaoRepository {

        private final PedidoRecuperacaoJpaRepository jpa;

        public PedidosRecuperacao(PedidoRecuperacaoJpaRepository jpa) {
            this.jpa = jpa;
        }

        @Override
        public PedidoRecuperacao guardar(PedidoRecuperacao pedido) {
            return jpa.save(pedido);
        }

        @Override
        public Optional<PedidoRecuperacao> buscarPorCodigoHash(String codigoHash) {
            return jpa.findByCodigoHash(codigoHash);
        }

        @Override
        public long contarDoGestorDesde(UUID gestorId, Instant desde) {
            return jpa.countByGestorIdAndCriadoEmAfter(gestorId, desde);
        }
    }

    @Repository
    public static class SubscricoesPush implements SubscricaoPushRepository {

        private final SubscricaoPushJpaRepository jpa;

        public SubscricoesPush(SubscricaoPushJpaRepository jpa) {
            this.jpa = jpa;
        }

        @Override
        public SubscricaoPush guardar(SubscricaoPush subscricao) {
            return jpa.save(subscricao);
        }

        @Override
        public Optional<SubscricaoPush> buscarPorEndpoint(String endpoint) {
            return jpa.findByEndpoint(endpoint);
        }

        @Override
        public List<SubscricaoPush> listarDoGestor(UUID gestorId) {
            return jpa.findByGestorIdOrderByCriadaEmAsc(gestorId);
        }

        @Override
        public void apagar(SubscricaoPush subscricao) {
            jpa.delete(subscricao);
        }

        @Override
        @org.springframework.transaction.annotation.Transactional
        public void apagarPorEndpoint(String endpoint) {
            jpa.apagarPorEndpoint(endpoint);
        }
    }

    @Repository
    public static class VerificacoesEmail implements VerificacaoEmailRepository {

        private final VerificacaoEmailJpaRepository jpa;

        public VerificacoesEmail(VerificacaoEmailJpaRepository jpa) {
            this.jpa = jpa;
        }

        @Override
        public VerificacaoEmail guardar(VerificacaoEmail verificacao) {
            return jpa.save(verificacao);
        }

        @Override
        public Optional<VerificacaoEmail> buscarPorCodigoHash(String codigoHash) {
            return jpa.findByCodigoHash(codigoHash);
        }

        @Override
        public long contarEnviadasDoGestorDesde(UUID gestorId, Instant desde) {
            return jpa.countByGestorIdAndEnviadaTrueAndCriadoEmAfter(gestorId, desde);
        }
    }

    @Repository
    public static class TentativasLogin implements TentativaLoginRepository {

        private final TentativaLoginJpaRepository jpa;

        public TentativasLogin(TentativaLoginJpaRepository jpa) {
            this.jpa = jpa;
        }

        @Override
        public TentativaLoginFalhada guardar(TentativaLoginFalhada tentativa) {
            return jpa.save(tentativa);
        }

        @Override
        public long contarDoEmailDesde(String email, Instant desde) {
            return jpa.countByEmailAndCriadoEmAfter(email, desde);
        }
    }

    @Repository
    public static class MensagensSuporte implements MensagemSuporteRepository {

        private final MensagemSuporteJpaRepository jpa;

        public MensagensSuporte(MensagemSuporteJpaRepository jpa) {
            this.jpa = jpa;
        }

        @Override
        public MensagemSuporte guardar(MensagemSuporte mensagem) {
            return jpa.save(mensagem);
        }

        @Override
        public long contarDoIpDesde(String ip, Instant desde) {
            return jpa.countByIpAndCriadoEmAfter(ip, desde);
        }
    }

    @Repository
    public static class Bocas implements com.ligarecord.repository.BocaRepository {

        private final BocaJpaRepository jpa;
        private final ReacaoBocaJpaRepository reacoes;

        public Bocas(BocaJpaRepository jpa, ReacaoBocaJpaRepository reacoes) {
            this.jpa = jpa;
            this.reacoes = reacoes;
        }

        @Override
        public com.ligarecord.domain.Boca guardar(com.ligarecord.domain.Boca boca) {
            return jpa.save(boca);
        }

        @Override
        public Optional<com.ligarecord.domain.Boca> buscarPorId(UUID id) {
            return jpa.findById(id);
        }

        @Override
        public List<com.ligarecord.domain.Boca> listarDaJornada(UUID jornadaId) {
            return jpa.findByJornadaIdOrderByCriadaEmAsc(jornadaId);
        }

        @Override
        public long contarDoAutorDesde(UUID autorId, Instant desde) {
            return jpa.countByAutorIdAndCriadaEmGreaterThanEqual(autorId, desde);
        }

        @Override
        public void apagar(com.ligarecord.domain.Boca boca) {
            reacoes.apagarDaBoca(boca.getId());
            jpa.delete(boca);
        }

        @Override
        public com.ligarecord.domain.ReacaoBoca guardarReacao(com.ligarecord.domain.ReacaoBoca reacao) {
            return reacoes.saveAndFlush(reacao);
        }

        @Override
        public Optional<com.ligarecord.domain.ReacaoBoca> buscarReacao(UUID bocaId, UUID autorId, String codigo) {
            return reacoes.findByBocaIdAndAutorIdAndCodigo(bocaId, autorId, codigo);
        }

        @Override
        public List<com.ligarecord.domain.ReacaoBoca> listarReacoes(java.util.Collection<UUID> bocaIds) {
            return bocaIds.isEmpty() ? List.of() : reacoes.findByBocaIdIn(bocaIds);
        }

        @Override
        public void apagarReacao(com.ligarecord.domain.ReacaoBoca reacao) {
            reacoes.delete(reacao);
        }
    }
}
