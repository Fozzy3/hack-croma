package com.hackcroma.demo.infrastructure;

import com.hackcroma.demo.DemoModule;
import com.hackcroma.demo.application.RedTeamService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.server.ResponseStatusException;

/**
 * La corrida nocturna del agente atacante: por defecto 500 intentos a las 2:00 de Bogotá, con una semilla nueva cada
 * noche (queda guardada para repetirla). Se apaga con REDTEAM_PROGRAMADO=false; también con MODULE_DEMO=false, que
 * apaga todo el módulo. En las pruebas está apagada.
 */
@Configuration
@EnableScheduling
@DemoModule
@ConditionalOnProperty(prefix = "redteam.programado", name = "activo", havingValue = "true", matchIfMissing = true)
public class RedTeamProgramado {

    private static final Logger LOG = LoggerFactory.getLogger(RedTeamProgramado.class);

    private final RedTeamService redTeam;
    private final int n;

    public RedTeamProgramado(RedTeamService redTeam, @Value("${redteam.programado.n:500}") int n) {
        this.redTeam = redTeam;
        this.n = n;
    }

    @Scheduled(cron = "${redteam.programado.cron:0 0 2 * * *}", zone = "${redteam.programado.zona:America/Bogota}")
    public void correr() {
        try {
            redTeam.correr(n, null, "programada", null);
        } catch (ResponseStatusException e) {
            LOG.warn("agente atacante: la corrida nocturna no arrancó: {}", e.getReason());
        }
    }
}
