package com.ligarecord.web;

import com.ligarecord.domain.Equipa;
import com.ligarecord.domain.Gestor;
import com.ligarecord.domain.Liga;
import com.ligarecord.repository.EquipaRepository;
import com.ligarecord.repository.GestorRepository;
import com.ligarecord.repository.TreinadorRepository;
import com.ligarecord.security.GestorAutenticado;
import com.ligarecord.service.ClassificacaoService;
import com.ligarecord.service.DividaService;
import com.ligarecord.service.MedalhasService;
import com.ligarecord.service.RivalidadeService;
import com.ligarecord.web.dto.ClassificacaoDto;
import com.ligarecord.web.dto.LigaDetalheDto;
import com.ligarecord.web.dto.LigaDto;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * A vista de um treinador sobre as ligas em que treina alguma equipa: só
 * leitura, sem nenhuma das acções de gestão que {@link LigaController}
 * expõe. A autorização não é por dono da liga (o treinador não é o gestor),
 * mas por ter algum {@link Equipa} nessa liga através do seu {@code Treinador}.
 */
@RestController
@RequestMapping("/api/minhas-ligas")
public class MinhasLigasController {

    private final TreinadorRepository treinadorRepository;
    private final EquipaRepository equipaRepository;
    private final GestorRepository gestorRepository;
    private final ClassificacaoService classificacaoService;
    private final DividaService dividaService;
    private final MedalhasService medalhasService;
    private final RivalidadeService rivalidadeService;
    private final com.ligarecord.service.JantarService jantarService;

    public MinhasLigasController(TreinadorRepository treinadorRepository,
                                 EquipaRepository equipaRepository,
                                 GestorRepository gestorRepository,
                                 ClassificacaoService classificacaoService,
                                 DividaService dividaService,
                                 MedalhasService medalhasService,
                                 RivalidadeService rivalidadeService,
                                 com.ligarecord.service.JantarService jantarService) {
        this.jantarService = jantarService;
        this.treinadorRepository = treinadorRepository;
        this.equipaRepository = equipaRepository;
        this.gestorRepository = gestorRepository;
        this.classificacaoService = classificacaoService;
        this.dividaService = dividaService;
        this.medalhasService = medalhasService;
        this.rivalidadeService = rivalidadeService;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<LigaDto> listar(@AuthenticationPrincipal GestorAutenticado autenticado) {
        Gestor conta = conta(autenticado);

        // Distintas por id: a mesma liga pode aparecer duas vezes se a conta
        // treinar mais do que uma equipa nela.
        return equipasTreinadas(conta).stream()
                .map(Equipa::getLiga)
                .collect(Collectors.toMap(Liga::getId, liga -> liga, (a, b) -> a, LinkedHashMap::new))
                .values().stream()
                .map(LigaDto::de)
                .toList();
    }

    @GetMapping("/{ligaId}")
    @Transactional(readOnly = true)
    public LigaDetalheDto detalhe(@AuthenticationPrincipal GestorAutenticado autenticado,
                                  @PathVariable UUID ligaId) {
        Gestor conta = conta(autenticado);

        List<Equipa> minhas = equipasTreinadas(conta).stream()
                .filter(equipa -> equipa.getLiga().getId().equals(ligaId))
                .toList();
        if (minhas.isEmpty()) {
            throw new RecursoNaoEncontradoException("Liga não encontrada.");
        }
        Liga liga = minhas.get(0).getLiga();

        List<ClassificacaoDto> classificacao = ClassificacaoDto.de(
                classificacaoService.calcularClassificacao(liga),
                classificacaoService.movimentoDaUltimaJornada(liga));
        // O pote é da liga toda, não das equipas desta conta: são valores
        // agregados, não dizem quanto cada equipa deve.
        return LigaDetalheDto.de(liga, classificacao, dividaService.calcularPoteDaLiga(liga),
                minhas.stream().map(Equipa::getId).toList());
    }

    /**
     * A época de uma equipa da liga onde a conta treina: de qualquer equipa
     * dessa liga, não só da sua, porque são pontos e lugares, que a tabela já
     * mostra a todos. Nada de dinheiro.
     */
    @GetMapping("/{ligaId}/equipas/{equipaId}/epoca")
    @Transactional(readOnly = true)
    public List<ClassificacaoService.JornadaDaEquipa> epoca(@AuthenticationPrincipal GestorAutenticado autenticado,
                                                            @PathVariable UUID ligaId,
                                                            @PathVariable UUID equipaId) {
        Liga liga = ligaTreinada(autenticado, ligaId);
        return classificacaoService.epocaDaEquipa(liga, equipaDaLiga(liga, equipaId));
    }

    /** Quem está a caminho de pagar o jantar. Ver {@link com.ligarecord.service.JantarService}. */
    @GetMapping("/{ligaId}/jantar")
    @Transactional(readOnly = true)
    public com.ligarecord.service.JantarService.Previsao jantar(@AuthenticationPrincipal GestorAutenticado autenticado,
                                                                 @PathVariable UUID ligaId) {
        return jantarService.previsao(ligaTreinada(autenticado, ligaId));
    }

    /** As medalhas de uma equipa da liga. Ver {@link MedalhasService}. */
    @GetMapping("/{ligaId}/equipas/{equipaId}/medalhas")
    @Transactional(readOnly = true)
    public List<MedalhasService.Medalha> medalhas(@AuthenticationPrincipal GestorAutenticado autenticado,
                                                  @PathVariable UUID ligaId,
                                                  @PathVariable UUID equipaId) {
        Liga liga = ligaTreinada(autenticado, ligaId);
        return medalhasService.daEquipa(liga, equipaDaLiga(liga, equipaId));
    }

    /** Frente a frente entre duas equipas da liga. Ver {@link RivalidadeService}. */
    @GetMapping("/{ligaId}/rivalidade")
    @Transactional(readOnly = true)
    public RivalidadeService.FrenteAFrente rivalidade(@AuthenticationPrincipal GestorAutenticado autenticado,
                                                      @PathVariable UUID ligaId,
                                                      @org.springframework.web.bind.annotation.RequestParam UUID a,
                                                      @org.springframework.web.bind.annotation.RequestParam UUID b) {
        Liga liga = ligaTreinada(autenticado, ligaId);
        return rivalidadeService.frenteAFrente(liga, equipaDaLiga(liga, a), equipaDaLiga(liga, b));
    }

    /** Uma liga onde esta conta treina alguma equipa; 404 nas outras. */
    private Liga ligaTreinada(GestorAutenticado autenticado, UUID ligaId) {
        return equipasTreinadas(conta(autenticado)).stream()
                .map(Equipa::getLiga)
                .filter(l -> l.getId().equals(ligaId))
                .findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Liga não encontrada."));
    }

    private static Equipa equipaDaLiga(Liga liga, UUID equipaId) {
        return liga.getEquipas().stream()
                .filter(e -> e.getId().equals(equipaId))
                .findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Equipa não encontrada."));
    }

    private List<Equipa> equipasTreinadas(Gestor conta) {
        return treinadorRepository.buscarPorConta(conta).stream()
                .flatMap(treinador -> equipaRepository.buscarPorTreinador(treinador).stream())
                .toList();
    }

    private Gestor conta(GestorAutenticado autenticado) {
        return gestorRepository.buscarPorId(autenticado.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Conta não encontrada."));
    }
}
