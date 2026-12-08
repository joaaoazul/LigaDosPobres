package com.ligarecord.push;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Liga o push se houver chaves VAPID no ambiente (VAPID_PUBLIC e
 * VAPID_PRIVATE, em base64url). Sem elas a aplicação arranca na mesma e as
 * notificações ficam escondidas: é o normal em desenvolvimento.
 *
 * <p>As chaves geram-se uma vez e ficam para sempre: trocá-las deixa de
 * servir todas as subscrições que já existem, e cada pessoa teria de ligar as
 * notificações outra vez.
 */
@Configuration
public class ConfiguracaoDePush {

    public static final String FILA_DE_PUSH = "filaDePush";

    private static final Logger LOG = LoggerFactory.getLogger(ConfiguracaoDePush.class);

    @Bean
    public EnviadorPush enviadorPush(@Value("${push.vapid.publica:}") String publica,
                                     @Value("${push.vapid.privada:}") String privada,
                                     @Value("${push.vapid.assunto:${app.url:http://localhost:8080}}") String assunto) {
        if (publica.isBlank() || privada.isBlank()) {
            LOG.info("Sem VAPID_PUBLIC/VAPID_PRIVATE: as notificações push ficam desligadas.");
            return new EnviadorPushDesligado();
        }
        return new EnviadorPushHttp(new Vapid(ChavesP256.deBase64Url(publica), ChavesP256.deBase64Url(privada), assunto));
    }

    /**
     * Uma fila própria, separada da dos emails: o push não tem o limite do
     * Resend, e não deve ficar à espera do compasso entre emails.
     */
    @Bean(name = FILA_DE_PUSH)
    public ThreadPoolTaskExecutor filaDePush() {
        ThreadPoolTaskExecutor fila = new ThreadPoolTaskExecutor();
        fila.setCorePoolSize(1);
        fila.setMaxPoolSize(1);
        fila.setQueueCapacity(2000);
        fila.setThreadNamePrefix("push-");
        fila.setWaitForTasksToCompleteOnShutdown(true);
        fila.setAwaitTerminationSeconds(20);
        fila.initialize();
        return fila;
    }

    static class EnviadorPushDesligado implements EnviadorPush {
        @Override
        public boolean ligado() {
            return false;
        }

        @Override
        public String chavePublica() {
            return null;
        }

        @Override
        public Resultado enviar(String endpoint, String p256dh, String auth, byte[] mensagem) {
            return Resultado.FALHOU;
        }
    }
}
