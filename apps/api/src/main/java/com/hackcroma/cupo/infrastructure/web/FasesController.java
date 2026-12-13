package com.hackcroma.cupo.infrastructure.web;

import com.hackcroma.cupo.application.FasesUrgencia;
import com.hackcroma.cupo.application.SimuladorFases;
import com.hackcroma.cupo.domain.Fase;
import com.hackcroma.cupo.domain.SolicitudAsignacion;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Fases de la urgencia. `fecha` (AAAA-MM-DD) solo existe aquí: POST /asignaciones siempre evalúa con
 * la fecha de hoy, y la simulación nunca guarda nada.
 */
@RestController
public class FasesController {

    private final FasesUrgencia fases;
    private final SimuladorFases simulador;

    public FasesController(FasesUrgencia fases, SimuladorFases simulador) {
        this.fases = fases;
        this.simulador = simulador;
    }

    /** Sin `fecha`, la fase de hoy. */
    @GetMapping("/cupo/fase")
    public Fase fase(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        return fases.fase(fecha);
    }

    /** Evalúa la asignación como si se pidiera en `fecha` (o el día `dia` de la emergencia) y lo deshace. */
    @PostMapping("/cupo/simular-fase")
    public SimuladorFases.Simulacion simular(@RequestBody SolicitudAsignacion s,
                                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
                                             @RequestParam(required = false) Integer dia) {
        if (dia != null && (dia < -30 || dia > 1000)) {
            throw new IllegalArgumentException("el día de la emergencia va de -30 a 1000");
        }
        LocalDate cuando = dia != null ? fases.declaratoria().plusDays(dia - 1L) : fecha;
        return simulador.simular(s, cuando);
    }
}
