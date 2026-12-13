package com.hackcroma.alertas.infrastructure.web;

import com.hackcroma.alertas.application.AlertaService;
import com.hackcroma.alertas.application.ExpedienteMarkdown;
import com.hackcroma.alertas.application.ExpedienteService;
import com.hackcroma.alertas.application.IntentosBloqueados;
import com.hackcroma.alertas.domain.Alerta;
import com.hackcroma.alertas.domain.PrecisionRegla;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Las alertas: listarlas, resolverlas, medir qué tanto acierta cada regla y exportar el expediente. */
@RestController
@RequestMapping("/alertas")
public class AlertaController {

    private final AlertaService alertas;
    private final ExpedienteService expedientes;
    private final IntentosBloqueados intentos;

    public AlertaController(AlertaService alertas, ExpedienteService expedientes, IntentosBloqueados intentos) {
        this.alertas = alertas;
        this.expedientes = expedientes;
        this.intentos = intentos;
    }

    @GetMapping
    public List<Alerta> listar() {
        return alertas.listar();
    }

    /** Precisión de cada regla según lo que decidió el supervisor: confirmadas / (confirmadas + descartadas). */
    @GetMapping("/precision")
    public List<PrecisionRegla> precision() {
        return alertas.precision();
    }

    /** Pesos que no se giraron porque una regla bloqueó o retuvo la operación, por regla y por municipio. */
    @GetMapping("/protegido")
    public IntentosBloqueados.Protegido protegido() {
        return intentos.protegido();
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

    /**
     * Expediente para la Contraloría, de una alerta abierta o resuelta: hechos, partes, evidencia, línea de tiempo,
     * cadena de custodia y normativa, con el SHA-256 de su contenido. Sin datos de personas naturales.
     * Lo exporta el supervisor o el coordinador (`X-Rol`); RolesConfig solo mira los POST, por eso se revisa aquí.
     */
    @GetMapping(value = "/{id}/expediente.json", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ExpedienteService.Expediente> expedienteJson(@PathVariable long id,
                                                                      @RequestHeader(value = "X-Rol", required = false) String rol) {
        ExpedienteService.exigirRol(rol);
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"expediente-alerta-%d.json\"".formatted(id))
                .body(expedientes.armar(id));
    }

    /** El mismo expediente en Markdown para imprimir, con la sección de cómo recalcular los hashes. */
    @GetMapping(value = "/{id}/expediente.md", produces = "text/markdown;charset=UTF-8")
    public ResponseEntity<String> expedienteMarkdown(@PathVariable long id,
                                                     @RequestHeader(value = "X-Rol", required = false) String rol) {
        ExpedienteService.exigirRol(rol);
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"expediente-alerta-%d.md\"".formatted(id))
                .body(ExpedienteMarkdown.de(expedientes.armar(id), "/alertas/%d/expediente.json".formatted(id)));
    }
}
