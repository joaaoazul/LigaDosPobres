package com.ligarecord.web;

import com.ligarecord.domain.Gestor;
import com.ligarecord.repository.GestorRepository;
import com.ligarecord.security.GestorAutenticado;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Preferências da própria conta. Hoje só uma: receber, ou não, os avisos de
 * dívida por email das ligas onde treina.
 *
 * <p>Só a própria pessoa mexe nisto: a conta é sempre a da sessão, nunca um id
 * vindo do pedido. Um gestor não consegue ligar os avisos de ninguém.
 *
 * <p>Debaixo de {@code /api/auth/}, como a mudança de password, e pela mesma
 * razão: é o prefixo que o {@code ContaAtivaFilter} deixa passar a uma conta
 * com a licença expirada. Um gestor nessa situação que também treine uma
 * equipa continua a receber avisos, e tem de os conseguir desligar.
 */
@RestController
@RequestMapping("/api/auth")
public class ContaController {

    /** {@code Boolean} e não {@code boolean}: um corpo sem o campo é um erro, não um "desligar". */
    public record AvisosDto(Boolean recebeAvisos) {
    }

    private final GestorRepository gestorRepository;

    public ContaController(GestorRepository gestorRepository) {
        this.gestorRepository = gestorRepository;
    }

    @GetMapping("/avisos")
    @Transactional(readOnly = true)
    public AvisosDto avisos(@AuthenticationPrincipal GestorAutenticado autenticado) {
        return new AvisosDto(conta(autenticado).isRecebeAvisos());
    }

    @PutMapping("/avisos")
    @Transactional
    public AvisosDto alterarAvisos(@AuthenticationPrincipal GestorAutenticado autenticado,
                                   @RequestBody AvisosDto pedido) {
        if (pedido == null || pedido.recebeAvisos() == null) {
            throw new IllegalArgumentException("Indica se queres receber os avisos.");
        }
        Gestor conta = conta(autenticado);
        conta.setRecebeAvisos(pedido.recebeAvisos());
        gestorRepository.guardar(conta);
        return new AvisosDto(conta.isRecebeAvisos());
    }

    private Gestor conta(GestorAutenticado autenticado) {
        return gestorRepository.buscarPorId(autenticado.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Conta não encontrada."));
    }
}
