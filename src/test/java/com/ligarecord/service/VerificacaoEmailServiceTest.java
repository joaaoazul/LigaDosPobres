package com.ligarecord.service;

import com.ligarecord.domain.Gestor;
import com.ligarecord.email.EnviadorDeEmail;
import com.ligarecord.repository.GestorRepository;
import com.ligarecord.repository.GestorRepositoryImpl;
import com.ligarecord.repository.VerificacaoEmailRepositoryImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class VerificacaoEmailServiceTest {

    private static class EnviadorDeTeste implements EnviadorDeEmail {
        record Mensagem(String para, String assunto, String corpo) {
        }

        final List<Mensagem> enviadas = new ArrayList<>();
        boolean falhar;

        @Override
        public boolean enviar(String para, String assunto, String texto, String html, String responderA) {
            if (falhar) {
                return false;
            }
            enviadas.add(new Mensagem(para, assunto, texto));
            return true;
        }
    }

    private static final Pattern CODIGO_NO_LINK = Pattern.compile("codigo=(\\S+)");

    private GestorRepository gestorRepository;
    private PasswordEncoder passwordEncoder;
    private EnviadorDeTeste enviador;
    private VerificacaoEmailService servico;
    private Gestor gestor;

    @BeforeEach
    void setUp() {
        gestorRepository = new GestorRepositoryImpl();
        passwordEncoder = new BCryptPasswordEncoder(4);
        enviador = new EnviadorDeTeste();
        servico = new VerificacaoEmailService(gestorRepository, new VerificacaoEmailRepositoryImpl(),
                passwordEncoder, enviador, new LinksDaAplicacao("https://liga.exemplo.pt"));

        gestor = new Gestor(UUID.randomUUID(), "joao@exemplo.pt", passwordEncoder.encode("passwordsegura"), "João");
        gestorRepository.guardar(gestor);
    }

    private String codigoDoUltimoEmail() {
        Matcher m = CODIGO_NO_LINK.matcher(enviador.enviadas.getLast().corpo());
        assertTrue(m.find(), "o email tem de trazer o código no link");
        return m.group(1);
    }

    @Test
    void umaContaNovaNasceComOEmailPorConfirmar() {
        assertFalse(gestor.isEmailVerificado());
    }

    @Test
    void enviarMandaOLinkParaOEmailDaConta() {
        assertEquals(VerificacaoEmailService.Envio.ENVIADO, servico.enviar(gestor.getId()));

        assertEquals("joao@exemplo.pt", enviador.enviadas.getFirst().para());
        assertTrue(enviador.enviadas.getFirst().corpo()
                .contains("https://liga.exemplo.pt/verificar-email.html?codigo="));
    }

    @Test
    void oLinkConfirmaOEmail() {
        servico.enviar(gestor.getId());

        servico.confirmar(codigoDoUltimoEmail());

        assertTrue(gestor.isEmailVerificado());
    }

    @Test
    void abrirOMesmoLinkDuasVezesNaoDaErro() {
        servico.enviar(gestor.getId());
        String codigo = codigoDoUltimoEmail();
        servico.confirmar(codigo);

        assertDoesNotThrow(() -> servico.confirmar(codigo));
    }

    @Test
    void umCodigoInventadoNaoConfirmaNada() {
        servico.enviar(gestor.getId());

        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> servico.confirmar("inventado"));
        assertTrue(erro.getMessage().contains("não é válido"));
        assertFalse(gestor.isEmailVerificado());
    }

    @Test
    void naoVoltaAEnviarAQuemJaConfirmou() {
        gestor.marcarEmailVerificado();

        assertEquals(VerificacaoEmailService.Envio.JA_CONFIRMADO, servico.enviar(gestor.getId()));
        assertTrue(enviador.enviadas.isEmpty());
    }

    @Test
    void travaOReenvioRepetido() {
        for (int i = 0; i < VerificacaoEmailService.MAXIMO_POR_JANELA; i++) {
            assertEquals(VerificacaoEmailService.Envio.ENVIADO, servico.enviar(gestor.getId()));
        }

        assertEquals(VerificacaoEmailService.Envio.LIMITE_ATINGIDO, servico.enviar(gestor.getId()));
        assertEquals(VerificacaoEmailService.MAXIMO_POR_JANELA, enviador.enviadas.size());
    }

    @Test
    void dizQuandoOEmailNaoSaiu() {
        enviador.falhar = true;

        assertEquals(VerificacaoEmailService.Envio.FALHOU, servico.enviar(gestor.getId()));
    }

    @Test
    void osEnviosFalhadosNaoGastamOTravao() {
        enviador.falhar = true;
        for (int i = 0; i < VerificacaoEmailService.MAXIMO_POR_JANELA + 2; i++) {
            servico.enviar(gestor.getId());
        }
        enviador.falhar = false;

        assertEquals(VerificacaoEmailService.Envio.ENVIADO, servico.enviar(gestor.getId()));
    }

    @Test
    void corrigirOEmailMandaOLinkParaONovo() {
        VerificacaoEmailService.Envio envio = servico.alterarEmail(gestor.getId(), "passwordsegura", " Joao@Certo.PT ");

        assertEquals(VerificacaoEmailService.Envio.ENVIADO, envio);
        assertEquals("joao@certo.pt", gestor.getEmail());
        assertEquals("joao@certo.pt", enviador.enviadas.getLast().para());
        assertFalse(gestor.isEmailVerificado());
    }

    @Test
    void oLinkDoEmailAntigoNaoConfirmaONovo() {
        servico.enviar(gestor.getId());
        String codigoAntigo = codigoDoUltimoEmail();

        servico.alterarEmail(gestor.getId(), "passwordsegura", "joao@certo.pt");

        assertThrows(IllegalArgumentException.class, () -> servico.confirmar(codigoAntigo));
        assertFalse(gestor.isEmailVerificado());

        servico.confirmar(codigoDoUltimoEmail());
        assertTrue(gestor.isEmailVerificado());
    }

    @Test
    void mudarUmEmailConfirmadoAvisaOAntigo() {
        gestor.marcarEmailVerificado();

        servico.alterarEmail(gestor.getId(), "passwordsegura", "joao@certo.pt");

        assertEquals(2, enviador.enviadas.size());
        assertEquals("joao@exemplo.pt", enviador.enviadas.getFirst().para());
        assertTrue(enviador.enviadas.getFirst().corpo().contains("joao@certo.pt"));
        assertFalse(gestor.isEmailVerificado(), "a confirmação do antigo não passa para o novo");
    }

    @Test
    void mudarOEmailPedeAPassword() {
        assertThrows(IllegalArgumentException.class,
                () -> servico.alterarEmail(gestor.getId(), "errada", "joao@certo.pt"));
        assertEquals("joao@exemplo.pt", gestor.getEmail());
        assertTrue(enviador.enviadas.isEmpty());
    }

    @Test
    void naoDeixaFicarComOEmailDeOutraConta() {
        gestorRepository.guardar(new Gestor(UUID.randomUUID(), "outro@exemplo.pt", "x", "Outro"));

        assertThrows(IllegalStateException.class,
                () -> servico.alterarEmail(gestor.getId(), "passwordsegura", "outro@exemplo.pt"));
        assertEquals("joao@exemplo.pt", gestor.getEmail());
    }

    @Test
    void recusaOMesmoEmail() {
        assertThrows(IllegalArgumentException.class,
                () -> servico.alterarEmail(gestor.getId(), "passwordsegura", "JOAO@exemplo.pt"));
    }
}
