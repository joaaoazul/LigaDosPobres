package com.ligarecord.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * A fila dos avisos por email.
 *
 * <p>Uma thread só, de propósito. Os avisos de um bloco saem todos ao mesmo
 * tempo (uma liga de vinte equipas são vinte emails), e o Resend limita os
 * pedidos por segundo: em paralelo, metade voltava com 429 e não saía. Em fila,
 * com o compasso de {@code AvisosDeDivida}, saem todos, só que um a um.
 *
 * <p>A fila vive em memória: um deploy a meio de uma fornada perde o que lá
 * ficou por enviar. Para avisos que se podem repetir com "Lembrar quem deve",
 * é um preço aceitável; uma fila persistente era peso a mais para isto.
 */
@Configuration
@EnableAsync
public class ConfiguracaoDeAvisos {

    public static final String FILA_DE_AVISOS = "filaDeAvisos";

    @Bean(name = FILA_DE_AVISOS)
    public ThreadPoolTaskExecutor filaDeAvisos() {
        ThreadPoolTaskExecutor fila = new ThreadPoolTaskExecutor();
        fila.setCorePoolSize(1);
        fila.setMaxPoolSize(1);
        fila.setQueueCapacity(2000);
        fila.setThreadNamePrefix("avisos-");
        // No fim, deixa sair o que já estava na fila, até um limite: num
        // reinício normal os avisos de um bloco acabado de fechar não se perdem.
        fila.setWaitForTasksToCompleteOnShutdown(true);
        fila.setAwaitTerminationSeconds(30);
        fila.initialize();
        return fila;
    }
}
