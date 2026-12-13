package com.hackcroma.blockchain.infrastructure;

import com.hackcroma.blockchain.BlockchainModule;
import com.hackcroma.blockchain.application.SelloService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Sella la cadena cada `sello.cada-minutos` (60 por defecto) si cambió desde el último sello. Se apaga con
 * `SELLO_PROGRAMADO=false`; en las pruebas está apagado. Una falla de la TSA solo deja una línea en el log.
 */
@Configuration
@EnableScheduling
@BlockchainModule
@ConditionalOnBooleanProperty(name = "sello.programado", matchIfMissing = true)
public class SelloProgramado {

    private static final Logger log = LoggerFactory.getLogger(SelloProgramado.class);

    private final SelloService sellos;

    public SelloProgramado(SelloService sellos) {
        this.sellos = sellos;
    }

    @Scheduled(fixedDelayString = "${sello.cada-minutos:60}", initialDelayString = "${sello.primero-en-minutos:5}",
            timeUnit = TimeUnit.MINUTES)
    public void sellar() {
        try {
            if (sellos.hayNovedad()) {
                sellos.sellar();
            }
        } catch (RuntimeException e) {
            log.warn("no se pudo sellar la cadena", e);
        }
    }
}
