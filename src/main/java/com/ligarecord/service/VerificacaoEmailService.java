package com.ligarecord.service;

import com.ligarecord.domain.Gestor;
import com.ligarecord.domain.VerificacaoEmail;
import com.ligarecord.email.EnviadorDeEmail;
import com.ligarecord.email.ModeloDeEmail;
import com.ligarecord.repository.GestorRepository;
import com.ligarecord.repository.VerificacaoEmailRepository;
import com.ligarecord.web.RecursoNaoEncontradoException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Confirmação do email das contas.
 *
 * <p>Não bloqueia ninguém de entrar: o registo já é só por convite, e trancar a
 * conta até ao clique só atrasava quem quer começar. O que a confirmação muda
 * é para onde vão os emails que não foram pedidos: os avisos de dívida só saem
 * para um email confirmado, para uma gralha no registo não os mandar para a
 * caixa de um desconhecido. Enquanto não confirma, a pessoa vê um aviso no topo
 * e pode corrigir o email sem ajuda de ninguém.
 */
@Service
public class VerificacaoEmailService {

    private static final Logger LOG = LoggerFactory.getLogger(VerificacaoEmailService.class);

    /** Três dias: dá para quem só vê o email ao fim de semana. */
    static final Duration VALIDADE = Duration.ofDays(3);

    static final Duration JANELA_LIMITE = Duration.ofHours(1);
    static final int MAXIMO_POR_JANELA = 3;

    private static final String LINK_INVALIDO = "O link de confirmação não é válido ou já expirou.";

    public enum Envio { ENVIADO, JA_CONFIRMADO, LIMITE_ATINGIDO, FALHOU }

    private final GestorRepository gestorRepository;
    private final VerificacaoEmailRepository verificacaoRepository;
    private final PasswordEncoder passwordEncoder;
    private final EnviadorDeEmail email;
    private final LinksDaAplicacao links;

    public VerificacaoEmailService(GestorRepository gestorRepository,
                                   VerificacaoEmailRepository verificacaoRepository,
                                   PasswordEncoder passwordEncoder,
                                   EnviadorDeEmail email,
                                   LinksDaAplicacao links) {
        this.gestorRepository = gestorRepository;
        this.verificacaoRepository = verificacaoRepository;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.links = links;
    }

    /**
     * Manda o link de confirmação para o email que a conta tem agora.
     *
     * <p>Por id e não pela entidade: é chamado depois do registo, já noutra
     * transação.
     */
    @Transactional
    public Envio enviar(UUID gestorId) {
        Gestor gestor = gestorRepository.buscarPorId(gestorId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Conta não encontrada."));
        if (gestor.isEmailVerificado()) {
            return Envio.JA_CONFIRMADO;
        }
        return enviarPara(gestor);
    }

    /**
     * Confirma o email a partir do código do link. Funciona sem sessão: o link
     * abre muitas vezes no telemóvel, onde a pessoa não tem a conta aberta.
     *
     * <p>Abrir o mesmo link duas vezes não dá erro: a segunda vez encontra a
     * conta já confirmada com aquele email e responde que está tudo bem.
     */
    @Transactional
    public void confirmar(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            throw new IllegalArgumentException(LINK_INVALIDO);
        }
        VerificacaoEmail verificacao = verificacaoRepository
                .buscarPorCodigoHash(CodigosAleatorios.resumo(codigo.trim()))
                .orElseThrow(() -> new IllegalArgumentException(LINK_INVALIDO));

        Gestor gestor = verificacao.getGestor();
        boolean mesmoEmail = verificacao.getEmail().equals(gestor.getEmail());
        if (mesmoEmail && gestor.isEmailVerificado()) {
            return;
        }
        if (!verificacao.serveParaConfirmar()) {
            throw new IllegalArgumentException(LINK_INVALIDO);
        }

        gestor.marcarEmailVerificado();
        gestorRepository.guardar(gestor);
        verificacao.marcarUsado();
        verificacaoRepository.guardar(verificacao);
    }

    /**
     * Troca o email da própria conta e manda o link para o novo.
     *
     * <p>Pede a password, como a mudança de password: o email é o login e é
     * para onde vai a recuperação, por isso quem o mudasse num computador
     * destrancado ficava com a conta. Se o email antigo estava confirmado,
     * recebe um aviso da mudança: se não foi o dono, fica a saber.
     */
    @Transactional
    public Envio alterarEmail(UUID gestorId, String password, String emailNovo) {
        Gestor gestor = gestorRepository.buscarPorId(gestorId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Conta não encontrada."));

        if (password == null || !passwordEncoder.matches(password, gestor.getPasswordHash())) {
            throw new IllegalArgumentException("A password não está correcta.");
        }
        String normalizado = RegrasDeConta.emailNormalizado(emailNovo);
        if (normalizado.equals(gestor.getEmail())) {
            throw new IllegalArgumentException("Esse já é o email da tua conta.");
        }
        if (gestorRepository.buscarPorEmail(normalizado).isPresent()) {
            throw new IllegalStateException("Já existe uma conta com este email.");
        }

        String antigo = gestor.getEmail();
        boolean antigoConfirmado = gestor.isEmailVerificado();
        gestor.mudarEmail(normalizado);
        gestorRepository.guardar(gestor);

        if (antigoConfirmado) {
            ModeloDeEmail.Mensagem aviso = ModeloDeEmail.emailAlterado(
                    gestor.getNome(), normalizado, links.suporte());
            email.enviar(antigo, aviso.assunto(), aviso.texto(), aviso.html());
        }
        return enviarPara(gestor);
    }

    private Envio enviarPara(Gestor gestor) {
        Instant desde = Instant.now().minus(JANELA_LIMITE);
        if (verificacaoRepository.contarEnviadasDoGestorDesde(gestor.getId(), desde) >= MAXIMO_POR_JANELA) {
            LOG.warn("Limite de envios de confirmação de email atingido para a conta {}.", gestor.getId());
            return Envio.LIMITE_ATINGIDO;
        }

        String codigo = CodigosAleatorios.gerar();
        VerificacaoEmail verificacao = new VerificacaoEmail(
                UUID.randomUUID(), CodigosAleatorios.resumo(codigo), gestor, Instant.now().plus(VALIDADE));

        ModeloDeEmail.Mensagem mensagem = ModeloDeEmail.confirmacaoDeEmail(
                gestor.getNome(), links.verificarEmail(codigo), "dentro de " + VALIDADE.toDays() + " dias");
        boolean saiu = email.enviar(gestor.getEmail(), mensagem.assunto(), mensagem.texto(), mensagem.html());
        if (saiu) {
            verificacao.marcarEnviada();
        }
        // Guardado mesmo quando falha: o link pode ter saído apesar do erro
        // (um tempo esgotado depois de o servidor de email o aceitar), e
        // nesse caso tem de funcionar quando a pessoa carregar nele.
        verificacaoRepository.guardar(verificacao);
        return saiu ? Envio.ENVIADO : Envio.FALHOU;
    }
}
