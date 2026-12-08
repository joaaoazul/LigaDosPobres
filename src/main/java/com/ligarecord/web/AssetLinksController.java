package com.ligarecord.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * O {@code /.well-known/assetlinks.json} da app Android (Trusted Web Activity).
 *
 * <p>A app da Play Store é este site aberto num Chrome sem barra de endereço.
 * O Chrome só tira a barra se o domínio declarar, aqui, que confia na app: o
 * nome do pacote e a impressão SHA-256 do certificado com que ela foi
 * assinada. Sem esta declaração a app abre na mesma, mas com uma barra de
 * endereço por cima, e parece um site embrulhado.
 *
 * <p>As impressões vêm do ambiente ({@code ANDROID_SHA256}, separadas por
 * vírgulas) porque são duas e uma só se sabe depois de criar a app na Play
 * Console: a da chave de carregamento (a nossa) e a da chave com que a Google
 * assina o que distribui (Play App Signing). Sem nenhuma, a lista vai vazia,
 * que é uma declaração válida que não confia em ninguém.
 */
@RestController
public class AssetLinksController {

    /** 32 bytes em hexadecimal, separados por dois pontos, como o keytool os mostra. */
    private static final Pattern IMPRESSAO = Pattern.compile("^([0-9A-F]{2}:){31}[0-9A-F]{2}$");

    private final List<Map<String, Object>> declaracoes;

    public AssetLinksController(@Value("${android.pacote:com.minhaquota.app}") String pacote,
                                @Value("${android.sha256:}") String impressoes) {
        this.declaracoes = declaracoes(pacote, impressoes);
    }

    @GetMapping(value = "/.well-known/assetlinks.json", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<List<Map<String, Object>>> assetLinks() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic())
                .body(declaracoes);
    }

    /**
     * Uma impressão mal copiada não dava erro em lado nenhum: a app abria com
     * a barra de endereço e ninguém sabia porquê. Por isso a aplicação recusa
     * arrancar com uma impressão que não tenha o formato do keytool.
     */
    static List<Map<String, Object>> declaracoes(String pacote, String impressoes) {
        List<String> lista = Arrays.stream(impressoes == null ? new String[0] : impressoes.split(","))
                .map(String::trim)
                .map(String::toUpperCase)
                .filter(s -> !s.isEmpty())
                .toList();
        for (String impressao : lista) {
            if (!IMPRESSAO.matcher(impressao).matches()) {
                throw new IllegalStateException(
                        "ANDROID_SHA256 tem uma impressão inválida (esperado AA:BB:... com 32 pares): " + impressao);
            }
        }
        if (lista.isEmpty()) {
            return List.of();
        }
        return List.of(Map.of(
                "relation", List.of("delegate_permission/common.handle_all_urls"),
                "target", Map.of(
                        "namespace", "android_app",
                        "package_name", pacote,
                        "sha256_cert_fingerprints", lista)));
    }
}
