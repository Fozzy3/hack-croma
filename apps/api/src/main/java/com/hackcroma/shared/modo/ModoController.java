package com.hackcroma.shared.modo;

import com.hackcroma.analisis.application.AnalisisService;
import com.hackcroma.analisis.infrastructure.persistence.AnalisisDb;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Le dice a la web qué datos ve: `real` (SECOP y RUES, con la fecha de corte de la bodega) o `demo` (ficticios).
 * Lo pide una vez al entrar para poner el distintivo y esconder lo que carga datos inventados.
 */
@RestController
public class ModoController {

    public record Modo(String modo, String fuente, String corte, boolean soloLectura) {
    }

    private static final Duration VIGENCIA = Duration.ofHours(1);

    private final ModoDatos modo;
    private final SoloLectura soloLectura;
    private final ObjectProvider<AnalisisDb> bodega;
    private final ObjectProvider<AnalisisService> analisis;
    private volatile String corte;
    private volatile Instant leido = Instant.EPOCH;

    public ModoController(ModoDatos modo, SoloLectura soloLectura, ObjectProvider<AnalisisDb> bodega,
                          ObjectProvider<AnalisisService> analisis) {
        this.modo = modo;
        this.soloLectura = soloLectura;
        this.bodega = bodega;
        this.analisis = analisis;
    }

    @GetMapping("/modo")
    public Modo modo() {
        if (!modo.real()) {
            return new Modo(ModoDatos.DEMO, "Datos ficticios", null, false);
        }
        return new Modo(ModoDatos.REAL, "SECOP II y RUES (datos abiertos)", corte(), soloLectura.actual());
    }

    /**
     * Fecha de corte de los contratos en la bodega (`core.corte`). Si la bodega no la trae, la firma del contrato del
     * sismo más reciente (la misma lectura, cacheada una hora, que usa /analisis/sismo). Null si no hay bodega o no
     * responde: el distintivo sale sin fecha.
     */
    private String corte() {
        if (Duration.between(leido, Instant.now()).compareTo(VIGENCIA) < 0) {
            return corte;
        }
        AnalisisDb db = bodega.getIfAvailable();
        if (db == null || !db.configurada()) {
            return null;
        }
        try {
            corte = db.one("SELECT CAST(CAST(fecha_corte AS date) AS text) AS corte FROM core.corte WHERE tabla = 'fact_contrato'", Map.of())
                    .map(f -> (String) f.get("corte")).orElseGet(this::ultimaFirma);
            leido = Instant.now();
        } catch (RuntimeException e) {
            LoggerFactory.getLogger(getClass()).warn("no se pudo leer el corte de la bodega: {}", e.getMessage());
        }
        return corte;
    }

    private String ultimaFirma() {
        AnalisisService a = analisis.getIfAvailable();
        String hoy = LocalDate.now().toString();
        return a == null ? null : a.contratosSismo().stream().map(c -> c.get("fecha_firma")).filter(Objects::nonNull)
                .map(String::valueOf).map(f -> f.length() > 10 ? f.substring(0, 10) : f).filter(f -> f.compareTo(hoy) <= 0)
                .max(String::compareTo).orElse(null);
    }
}
