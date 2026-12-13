package com.hackcroma.analisis.infrastructure;

import com.hackcroma.analisis.AnalisisModule;
import com.hackcroma.analisis.application.AnalisisService;
import com.hackcroma.analisis.application.ContrafactualService;
import com.hackcroma.analisis.infrastructure.persistence.AnalisisDb;
import java.util.concurrent.TimeUnit;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Los contratos del sismo y la máquina del tiempo tardan más de 10 s en frío: se leen al arrancar y cada 50 minutos,
 * antes de que venza la hora de caché, para que nadie espere con la pantalla abierta.
 */
@Configuration
@EnableScheduling
@AnalisisModule
public class Precalentado {

    private final AnalisisDb db;
    private final AnalisisService analisis;
    private final ContrafactualService contrafactual;

    public Precalentado(AnalisisDb db, AnalisisService analisis, ContrafactualService contrafactual) {
        this.db = db;
        this.analisis = analisis;
        this.contrafactual = contrafactual;
    }

    @Scheduled(fixedDelay = 50, timeUnit = TimeUnit.MINUTES)
    public void calentar() {
        if (!db.configurada()) {
            return;
        }
        try {
            analisis.refrescarSismo();
            contrafactual.refrescar();
        } catch (RuntimeException e) {
            LoggerFactory.getLogger(getClass()).warn("no se pudo precalentar el análisis: {}", e.getMessage());
        }
    }
}
