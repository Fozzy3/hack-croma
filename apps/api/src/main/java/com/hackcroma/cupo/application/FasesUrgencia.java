package com.hackcroma.cupo.application;

import com.hackcroma.cupo.domain.Fase;
import com.hackcroma.shared.Movimientos;
import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * La urgencia que se vence: cuenta los días desde `emergencia.fecha_declaratoria` y endurece las
 * reglas de la asignación directa según la fase ({@link Fase}). Los umbrales vienen de `app.fases`.
 * CupoService la llama desde un solo punto, al asignar.
 */
@Component
public class FasesUrgencia {

    private final JdbcTemplate jdbc;
    private final Fase.Umbrales umbrales;

    public FasesUrgencia(JdbcTemplate jdbc,
                         @Value("${app.fases.dias:15,90,365}") int[] dias,
                         @Value("${app.fases.porcentajes:100,50,20}") int[] porcentajes,
                         @Value("${app.fases.base-asignacion-directa:1500000000}") long base,
                         @Value("${app.fases.justificacion-reforzada:150}") int reforzada) {
        if (dias.length != 3 || porcentajes.length != 3) {
            throw new IllegalArgumentException("app.fases.dias y app.fases.porcentajes llevan tres valores cada uno");
        }
        this.jdbc = jdbc;
        this.umbrales = new Fase.Umbrales(dias[0], dias[1], dias[2], porcentajes[0], porcentajes[1], porcentajes[2],
                base, reforzada);
    }

    /** Marca de la transacción del simulador: solo ahí vale otra fecha distinta de hoy. */
    public static final Object SIMULACION = new Object();

    /**
     * La fecha con que se evalúa una operación. Fuera del simulador siempre es hoy: si alguien pasa otra,
     * se rechaza en vez de ignorarla callado.
     */
    static LocalDate fechaDeEvaluacion(LocalDate pedida) {
        LocalDate hoy = Movimientos.hoy();
        if (pedida == null || pedida.equals(hoy)) {
            return hoy;
        }
        if (!TransactionSynchronizationManager.hasResource(SIMULACION)) {
            throw new IllegalStateException("solo el simulador de fases evalúa una fecha distinta de hoy");
        }
        return pedida;
    }

    public LocalDate declaratoria() {
        return jdbc.queryForObject("SELECT fecha_declaratoria FROM emergencia WHERE id = 1", LocalDate.class);
    }

    public Fase fase(LocalDate fecha) {
        return Fase.de(declaratoria(), fecha == null ? Movimientos.hoy() : fecha, umbrales);
    }

    /** Deja en la asignación en qué fase se pidió y con qué justificación (C9: por qué). */
    void registrar(long asignacionId, Fase fase, String justificacion) {
        String texto = justificacion == null || justificacion.isBlank() ? null : Movimientos.texto(justificacion, "la justificación");
        jdbc.update("UPDATE asignacion SET fase = ?, dia_emergencia = ?, justificacion = ? WHERE id = ?",
                fase.numero(), fase.dia(), texto, asignacionId);
    }
}
