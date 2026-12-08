package com.ligarecord.push;

/** Quem entrega uma mensagem cifrada a um serviço de push. */
public interface EnviadorPush {

    enum Resultado {
        ENTREGUE,
        /** O serviço diz que a subscrição já não existe (404 ou 410): apaga-se. */
        EXPIRADA,
        FALHOU
    }

    /** Se há chaves VAPID: sem elas não se pode subscrever nem enviar nada. */
    boolean ligado();

    /** A chave pública VAPID em base64url, que o browser usa para subscrever. */
    String chavePublica();

    Resultado enviar(String endpoint, String p256dh, String auth, byte[] mensagem);
}
