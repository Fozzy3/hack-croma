package com.hackcroma.alertas.infrastructure.web;

import com.hackcroma.alertas.application.AlertaService;
import com.hackcroma.alertas.domain.Alerta;
import com.hackcroma.alertas.domain.PrecisionRegla;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/alertas")
public class AlertaController {

    private final AlertaService alertas;

    public AlertaController(AlertaService alertas) {
        this.alertas = alertas;
    }

    @GetMapping
    public List<Alerta> listar() {
        return alertas.listar();
    }

    /** Precisión de cada regla según lo que decidió el revisor: confirmadas / (confirmadas + descartadas). */
    @GetMapping("/precision")
    public List<PrecisionRegla> precision() {
        return alertas.precision();
    }

    @PostMapping("/{id}/liberar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void liberar(@PathVariable long id, @RequestBody Justificacion j, @RequestHeader("X-Rol") String rol) {
        alertas.resolver(id, true, j.motivo(), j.justificacion(), rol);
    }

    @PostMapping("/{id}/confirmar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmar(@PathVariable long id, @RequestBody Justificacion j, @RequestHeader("X-Rol") String rol) {
        alertas.resolver(id, false, j.motivo(), j.justificacion(), rol);
    }

    /** `motivo` es obligatorio: riesgo_confirmado, sin_soporte, falso_positivo, justificado, dato_erroneo u otro. */
    public record Justificacion(String motivo, String justificacion) {
    }
}
