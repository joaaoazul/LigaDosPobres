package com.ligarecord.web;

import com.ligarecord.domain.Liga;
import com.ligarecord.repository.LigaLogoRepository;
import com.ligarecord.service.ClassificacaoService;
import com.ligarecord.service.LinkPublicoService;
import com.ligarecord.web.dto.LigaPublicaDto;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;

/**
 * O que o link público abre, sem sessão: a página {@code /l/{codigo}} e os
 * dados que ela pede. Ver {@link com.ligarecord.service.LinkPublicoService}.
 *
 * <p>A página é servida daqui, e não como ficheiro estático, por causa da
 * pré-visualização: o WhatsApp e companhia leem o título e a descrição do HTML
 * e não correm JavaScript nenhum. Com o nome da liga no título, o link
 * aparece no grupo como "Liga do Bairro: classificação", e não como "Quota".
 *
 * <p>Um código que não existe e um link desligado respondem igual, para não
 * dizerem a quem tenta códigos ao calhas qual deles já serviu.
 */
@RestController
public class PublicoController {

    private static final String MODELO = "publico/liga.html";

    /**
     * Sem cache partilhada: um link desligado tem de deixar de mostrar a
     * classificação logo, e não quando expirar a cópia de um proxy.
     */
    private static final CacheControl SEM_CACHE = CacheControl.noCache().cachePrivate();

    private final LinkPublicoService linkPublico;
    private final ClassificacaoService classificacaoService;
    private final LigaLogoRepository ligaLogoRepository;
    private final com.ligarecord.service.RivalidadeService rivalidadeService;
    private final com.ligarecord.service.JantarService jantarService;
    private final String modelo;

    public PublicoController(LinkPublicoService linkPublico, ClassificacaoService classificacaoService,
                             LigaLogoRepository ligaLogoRepository,
                             com.ligarecord.service.RivalidadeService rivalidadeService,
                             com.ligarecord.service.JantarService jantarService) {
        this.jantarService = jantarService;
        this.linkPublico = linkPublico;
        this.classificacaoService = classificacaoService;
        this.ligaLogoRepository = ligaLogoRepository;
        this.rivalidadeService = rivalidadeService;
        this.modelo = lerModelo();
    }

    @GetMapping(value = "/l/{codigo}", produces = MediaType.TEXT_HTML_VALUE)
    @Transactional(readOnly = true)
    public ResponseEntity<String> pagina(@PathVariable String codigo) {
        Optional<Liga> liga = linkPublico.buscar(codigo);
        String titulo = liga.map(l -> l.getNome() + ": classificação").orElse("Link indisponível");
        String descricao = liga.isPresent()
                ? "A classificação e as jornadas da " + liga.get().getNome() + ", no Quota."
                : "Este link de classificação não existe ou foi desligado pelo gestor da liga.";
        String html = modelo
                .replace("{{titulo}}", escapar(titulo))
                .replace("{{descricao}}", escapar(descricao));
        return ResponseEntity.status(liga.isPresent() ? HttpStatus.OK : HttpStatus.NOT_FOUND)
                .cacheControl(SEM_CACHE)
                .header("X-Robots-Tag", "noindex, nofollow")
                .contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
                .body(html);
    }

    @GetMapping("/api/publico/ligas/{codigo}")
    @Transactional(readOnly = true)
    public ResponseEntity<LigaPublicaDto> liga(@PathVariable String codigo) {
        Liga liga = encontrar(codigo);
        return ResponseEntity.ok()
                .cacheControl(SEM_CACHE)
                .header("X-Robots-Tag", "noindex, nofollow")
                .body(LigaPublicaDto.de(liga, classificacaoService.calcularClassificacaoFechada(liga),
                        classificacaoService.movimentoDaUltimaJornada(liga)));
    }

    /**
     * Frente a frente entre duas equipas, pelo nome: a página pública não
     * mostra os identificadores, e o nome é único dentro da liga.
     */
    @GetMapping("/api/publico/ligas/{codigo}/rivalidade")
    @Transactional(readOnly = true)
    public ResponseEntity<com.ligarecord.service.RivalidadeService.FrenteAFrente> rivalidade(
            @PathVariable String codigo,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String a,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String b) {
        Liga liga = encontrar(codigo);
        return ResponseEntity.ok()
                .cacheControl(SEM_CACHE)
                .header("X-Robots-Tag", "noindex, nofollow")
                .body(rivalidadeService.frenteAFrente(liga, porNome(liga, a), porNome(liga, b)));
    }

    /** O jantar, sem os identificadores das equipas (a página pública não os mostra). */
    @GetMapping("/api/publico/ligas/{codigo}/jantar")
    @Transactional(readOnly = true)
    public ResponseEntity<com.ligarecord.service.JantarService.Previsao> jantar(@PathVariable String codigo) {
        com.ligarecord.service.JantarService.Previsao previsao = jantarService.previsao(encontrar(codigo));
        com.ligarecord.service.JantarService.Previsao semIds = new com.ligarecord.service.JantarService.Previsao(
                previsao.zona(), previsao.jornadasOficiais(), previsao.jornadasQueFaltam(),
                previsao.equipas().stream()
                        .map(e -> new com.ligarecord.service.JantarService.EquipaNoJantar(null, e.equipa(), e.lugar(),
                                e.pontos(), e.naZona(), e.probabilidade(), e.contas()))
                        .toList());
        return ResponseEntity.ok()
                .cacheControl(SEM_CACHE)
                .header("X-Robots-Tag", "noindex, nofollow")
                .body(semIds);
    }

    private static com.ligarecord.domain.Equipa porNome(Liga liga, String nome) {
        if (nome == null) {
            return null;
        }
        return liga.getEquipas().stream()
                .filter(e -> e.getNome().equalsIgnoreCase(nome.trim()))
                .findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Equipa não encontrada."));
    }

    @GetMapping("/api/publico/ligas/{codigo}/logo")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> logo(@PathVariable String codigo) {
        Liga liga = encontrar(codigo);
        byte[] dados = ligaLogoRepository.buscar(liga.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Esta liga não tem logo."));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(liga.getLogoTipo()))
                // Uma hora: o logo raramente muda, e um link desligado deixa
                // de dar a classificação logo; o logo, que é a cara pública da
                // liga, pode ficar mais um bocado numa cache.
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic())
                .body(dados);
    }

    private Liga encontrar(String codigo) {
        return linkPublico.buscar(codigo)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Este link não existe ou foi desligado pelo gestor da liga."));
    }

    private static String lerModelo() {
        try (var entrada = new ClassPathResource(MODELO).getInputStream()) {
            return new String(entrada.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Falta o modelo da página pública: " + MODELO, e);
        }
    }

    private static String escapar(String valor) {
        return valor.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
