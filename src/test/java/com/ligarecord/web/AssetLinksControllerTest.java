package com.ligarecord.web;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AssetLinksControllerTest {

    private static final String A = "14:6D:E9:83:C5:73:06:50:D8:EE:B9:95:2F:34:FC:64:16:A0:83:42:E6:1D:BE:A8:8A:04:96:B2:3F:CF:44:E5";
    private static final String B = "AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99";

    @Test
    void semImpressoesDeclaraUmaListaVazia() {
        assertThat(AssetLinksController.declaracoes("com.minhaquota.app", "")).isEmpty();
        assertThat(AssetLinksController.declaracoes("com.minhaquota.app", null)).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void declaraOPacoteEAsDuasImpressoes() {
        List<Map<String, Object>> d = AssetLinksController.declaracoes("com.minhaquota.app", A + ", " + B.toLowerCase());
        assertThat(d).hasSize(1);
        assertThat(d.get(0).get("relation")).isEqualTo(List.of("delegate_permission/common.handle_all_urls"));
        Map<String, Object> alvo = (Map<String, Object>) d.get(0).get("target");
        assertThat(alvo.get("namespace")).isEqualTo("android_app");
        assertThat(alvo.get("package_name")).isEqualTo("com.minhaquota.app");
        assertThat(alvo.get("sha256_cert_fingerprints")).isEqualTo(List.of(A, B));
    }

    @Test
    void recusaUmaImpressaoMalCopiada() {
        assertThatThrownBy(() -> AssetLinksController.declaracoes("com.minhaquota.app", A.substring(3)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ANDROID_SHA256");
    }
}
