package com.hackcroma.shared.web;

import java.time.Duration;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;

/**
 * Estado de un servicio en `/health`, con lo que tardó. Se recuerda diez segundos: `/health`
 * es público y no debe servir para golpear al servicio. El motivo de una falla va al log, no a la respuesta.
 */
public abstract class Sonda implements HealthIndicator {

    private static final long VIGENCIA = Duration.ofSeconds(10).toNanos();
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(Sonda.class);

    private final String siFalla;
    private Health ultima;
    private long cuando;

    /** `siFalla`: DOWN si sin él no se puede trabajar; DEGRADADO si lo demás sigue. */
    protected Sonda(String siFalla) {
        this.siFalla = siFalla;
    }

    protected boolean configurado() {
        return true;
    }

    /** Lanza una excepción si no responde. */
    protected abstract void probar();

    @Override
    public synchronized Health health() {
        if (ultima == null || System.nanoTime() - cuando > VIGENCIA) {
            ultima = medir();
            cuando = System.nanoTime();
        }
        return ultima;
    }

    private Health medir() {
        if (!configurado()) {
            return Health.unknown().withDetail("motivo", "sin configurar").build();
        }
        long inicio = System.nanoTime();
        Health.Builder estado = Health.up();
        try {
            probar();
        } catch (RuntimeException e) {
            log.warn("{} no responde: {}", getClass().getSimpleName(), e.getMessage());
            estado = Health.status(siFalla);
        }
        return estado.withDetail("ms", Duration.ofNanos(System.nanoTime() - inicio).toMillis()).build();
    }
}
