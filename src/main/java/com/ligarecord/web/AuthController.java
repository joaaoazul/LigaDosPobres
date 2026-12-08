package com.ligarecord.web;

import com.ligarecord.domain.Gestor;
import com.ligarecord.repository.GestorRepository;
import com.ligarecord.security.GestorAutenticado;
import com.ligarecord.service.GestorService;
import com.ligarecord.service.LimiteDeLoginService;
import com.ligarecord.service.RecuperacaoService;
import com.ligarecord.service.TreinadorContaService;
import com.ligarecord.service.VerificacaoEmailService;
import com.ligarecord.web.dto.AlterarPasswordRequest;
import com.ligarecord.web.dto.GestorDto;
import com.ligarecord.web.dto.LigarTreinadorRequest;
import com.ligarecord.web.dto.LoginRequest;
import com.ligarecord.web.dto.PedirRecuperacaoRequest;
import com.ligarecord.web.dto.RedefinirPasswordRequest;
import com.ligarecord.web.dto.RegistoRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final GestorService gestorService;
    private final RecuperacaoService recuperacaoService;
    private final TreinadorContaService treinadorContaService;
    private final LimiteDeLoginService limiteDeLoginService;
    private final GestorRepository gestorRepository;
    private final VerificacaoEmailService verificacaoEmailService;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository contextRepository = new HttpSessionSecurityContextRepository();

    public AuthController(GestorService gestorService,
                          RecuperacaoService recuperacaoService,
                          TreinadorContaService treinadorContaService,
                          LimiteDeLoginService limiteDeLoginService,
                          GestorRepository gestorRepository,
                          VerificacaoEmailService verificacaoEmailService,
                          AuthenticationManager authenticationManager) {
        this.verificacaoEmailService = verificacaoEmailService;
        this.gestorService = gestorService;
        this.recuperacaoService = recuperacaoService;
        this.treinadorContaService = treinadorContaService;
        this.limiteDeLoginService = limiteDeLoginService;
        this.gestorRepository = gestorRepository;
        this.authenticationManager = authenticationManager;
    }

    @PostMapping("/registo")
    public ResponseEntity<GestorDto> registar(@RequestBody RegistoRequest pedido,
                                              HttpServletRequest http,
                                              HttpServletResponse resposta) {
        Gestor gestor = gestorService.registar(
                pedido.email(), pedido.password(), pedido.nome(), pedido.codigo());

        // Regista e inicia sessão de imediato: evita pedir a password duas vezes seguidas.
        autenticar(pedido.email(), pedido.password(), http, resposta);
        enviarConfirmacaoDepoisDoRegisto(gestor.getId());

        return ResponseEntity.status(HttpStatus.CREATED).body(GestorDto.de(gestor));
    }

    /** Para quem aceita um convite de treinador e ainda não tem conta nenhuma. */
    @PostMapping("/registo-treinador")
    public ResponseEntity<GestorDto> registarTreinador(@RequestBody RegistoRequest pedido,
                                                        HttpServletRequest http,
                                                        HttpServletResponse resposta) {
        Gestor conta = treinadorContaService.registar(
                pedido.email(), pedido.password(), pedido.nome(), pedido.codigo());

        autenticar(pedido.email(), pedido.password(), http, resposta);
        enviarConfirmacaoDepoisDoRegisto(conta.getId());

        return ResponseEntity.status(HttpStatus.CREATED).body(GestorDto.de(conta));
    }

    /**
     * Para quem aceita um convite de treinador com sessão já aberta — já é
     * gestor de outra liga, ou já treina outra equipa — e liga o convite à
     * conta que já tem, sem criar um segundo login.
     */
    @PostMapping("/treinador/ligar")
    @Transactional
    public ResponseEntity<Void> ligarTreinador(@AuthenticationPrincipal GestorAutenticado autenticado,
                                               @RequestBody LigarTreinadorRequest pedido) {
        Gestor conta = gestorRepository.buscarPorId(autenticado.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Conta não encontrada."));
        treinadorContaService.ligar(pedido.codigo(), conta);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/login")
    public GestorDto login(@RequestBody LoginRequest pedido,
                           HttpServletRequest http,
                           HttpServletResponse resposta) {
        // Antes de gastar um BCrypt com a password que veio: um email que já
        // esgotou as tentativas nem chega a ser verificado.
        limiteDeLoginService.garantirNaoBloqueado(pedido.email());
        try {
            Authentication autenticacao = autenticar(pedido.email(), pedido.password(), http, resposta);
            return GestorDto.de((GestorAutenticado) autenticacao.getPrincipal());
        } catch (AuthenticationException e) {
            limiteDeLoginService.registarFalha(pedido.email());
            // Mensagem igual para email inexistente e password errada: não confirma
            // a quem tenta se um dado email tem conta.
            throw new CredenciaisInvalidasException("Email ou password incorretos.");
        }
    }

    /**
     * Muda a password do gestor com sessão aberta.
     *
     * <p>A sessão é invalidada a seguir, de propósito: quem mudou a password
     * volta a entrar com a nova, e qualquer sessão aberta noutro sítio deixa de
     * servir. Se a password foi mudada por se suspeitar que alguém a sabia, uma
     * sessão que continuasse viva tornava a mudança inútil.
     */
    @PostMapping("/password")
    public ResponseEntity<Void> alterarPassword(@AuthenticationPrincipal GestorAutenticado autenticado,
                                                @RequestBody AlterarPasswordRequest pedido,
                                                HttpServletRequest http) {
        gestorService.alterarPassword(autenticado.getId(), pedido.atual(), pedido.nova());

        HttpSession sessao = http.getSession(false);
        if (sessao != null) {
            sessao.invalidate();
        }
        SecurityContextHolder.clearContext();
        return ResponseEntity.noContent().build();
    }

    /**
     * Pede o link de recuperação.
     *
     * <p>Responde sempre 204, exista a conta ou não. Se distinguisse os dois
     * casos, este endereço passava a ser uma forma de descobrir quem tem conta
     * aqui, sem sequer precisar de tentar uma password.
     */
    @PostMapping("/recuperar")
    public ResponseEntity<Void> pedirRecuperacao(@RequestBody PedirRecuperacaoRequest pedido) {
        recuperacaoService.pedir(pedido.email());
        return ResponseEntity.noContent().build();
    }

    /** Redefine a password a partir do código do email. */
    @PostMapping("/recuperar/confirmar")
    public ResponseEntity<Void> confirmarRecuperacao(@RequestBody RedefinirPasswordRequest pedido) {
        recuperacaoService.redefinir(pedido.codigo(), pedido.password());
        return ResponseEntity.noContent().build();
    }

    public record EnvioDto(String resultado) {
        static EnvioDto de(VerificacaoEmailService.Envio envio) {
            return new EnvioDto(envio.name());
        }
    }

    public record ConfirmarEmailRequest(String codigo) {
    }

    public record AlterarEmailRequest(String email, String password) {
    }

    /** Volta a mandar o link de confirmação para o email da conta. */
    @PostMapping("/email/reenviar")
    public EnvioDto reenviarConfirmacao(@AuthenticationPrincipal GestorAutenticado autenticado) {
        return EnvioDto.de(verificacaoEmailService.enviar(autenticado.getId()));
    }

    /** Confirma o email a partir do código do link. Público: o link abre sem sessão. */
    @PostMapping("/email/confirmar")
    public ResponseEntity<Void> confirmarEmail(@RequestBody ConfirmarEmailRequest pedido) {
        verificacaoEmailService.confirmar(pedido.codigo());
        return ResponseEntity.noContent().build();
    }

    /** Corrige o email da conta e manda o link de confirmação para o novo. */
    @PostMapping("/email")
    public EnvioDto alterarEmail(@AuthenticationPrincipal GestorAutenticado autenticado,
                                 @RequestBody AlterarEmailRequest pedido) {
        return EnvioDto.de(verificacaoEmailService.alterarEmail(
                autenticado.getId(), pedido.password(), pedido.email()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest http) {
        HttpSession sessao = http.getSession(false);
        if (sessao != null) {
            sessao.invalidate();
        }
        SecurityContextHolder.clearContext();
        return ResponseEntity.noContent().build();
    }

    /** Usado pelo frontend para saber se deve mostrar a aplicação ou a página de login. */
    @GetMapping("/estado")
    public ResponseEntity<GestorDto> estado(Authentication autenticacao) {
        if (autenticacao == null || !(autenticacao.getPrincipal() instanceof GestorAutenticado gestor)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(GestorDto.de(gestor));
    }

    /**
     * A conta já está gravada quando isto corre: uma falha aqui não pode
     * transformar um registo que correu bem numa resposta de erro. A pessoa
     * vê o aviso no topo e pede outro link.
     */
    private void enviarConfirmacaoDepoisDoRegisto(java.util.UUID contaId) {
        try {
            verificacaoEmailService.enviar(contaId);
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(AuthController.class)
                    .warn("Não foi possível enviar a confirmação de email da conta {}.", contaId, e);
        }
    }

    private Authentication autenticar(String email, String password,
                                      HttpServletRequest http, HttpServletResponse resposta) {
        Authentication autenticacao = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        email == null ? "" : email.trim().toLowerCase(), password));

        SecurityContext contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(autenticacao);
        SecurityContextHolder.setContext(contexto);
        contextRepository.saveContext(contexto, http, resposta);

        return autenticacao;
    }
}
