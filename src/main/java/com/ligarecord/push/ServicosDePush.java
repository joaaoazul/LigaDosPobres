package com.ligarecord.push;

import java.net.URI;
import java.util.List;
import java.util.Locale;

/**
 * Os serviços de push para onde o servidor aceita mandar mensagens.
 *
 * <p>O endereço de uma subscrição vem do browser, ou seja, de quem faz o
 * pedido. Sem esta lista, qualquer conta podia "subscrever" um endereço à
 * escolha e pôr o servidor a fazer pedidos para a rede interna dele (SSRF).
 * Com ela, só saem pedidos para os serviços dos browsers.
 */
public final class ServicosDePush {

    /** Google (Chrome, Android), Mozilla (Firefox), Microsoft (Edge) e Apple (Safari). */
    private static final List<String> DOMINIOS = List.of(
            "fcm.googleapis.com", "android.googleapis.com",
            "push.services.mozilla.com",
            "notify.windows.com",
            "push.apple.com");

    private ServicosDePush() {
    }

    public static boolean aceita(String endpoint) {
        if (endpoint == null || endpoint.length() > 1000) {
            return false;
        }
        URI uri;
        try {
            uri = URI.create(endpoint);
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (!"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                || (uri.getPort() != -1 && uri.getPort() != 443)) {
            return false;
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        return DOMINIOS.stream().anyMatch(d -> host.equals(d) || host.endsWith("." + d));
    }
}
