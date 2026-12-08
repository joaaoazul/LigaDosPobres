package com.ligarecord.push;

import java.security.KeyPair;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;

/**
 * Gera um par de chaves VAPID para pôr no ambiente. Corre-se uma vez:
 *
 * <pre>java -cp target/classes com.ligarecord.push.GerarChavesVapid</pre>
 */
public final class GerarChavesVapid {

    private GerarChavesVapid() {
    }

    public static void main(String[] args) {
        KeyPair par = ChavesP256.gerar();
        System.out.println("VAPID_PUBLIC=" + ChavesP256.paraBase64Url(ChavesP256.crua((ECPublicKey) par.getPublic())));
        System.out.println("VAPID_PRIVATE=" + ChavesP256.paraBase64Url(ChavesP256.escalar((ECPrivateKey) par.getPrivate())));
    }
}
