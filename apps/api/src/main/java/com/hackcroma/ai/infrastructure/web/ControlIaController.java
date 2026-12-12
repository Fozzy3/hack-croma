package com.hackcroma.ai.infrastructure.web;

import com.hackcroma.ai.AiModule;
import com.hackcroma.ai.application.ExplicadorAlertas;
import com.hackcroma.ai.application.LectorFacturas;
import com.hackcroma.alertas.application.AlertaService;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** La IA dentro del control previo: copia y explica. No guarda nada ni cambia estados. */
@RestController
@RequestMapping("/ai")
@AiModule
public class ControlIaController {

    private final LectorFacturas lector;
    private final ExplicadorAlertas explicador;
    private final AlertaService alertas;

    public ControlIaController(LectorFacturas lector, ExplicadorAlertas explicador, AlertaService alertas) {
        this.lector = lector;
        this.explicador = explicador;
        this.alertas = alertas;
    }

    @PostMapping(value = "/facturas", consumes = MediaType.APPLICATION_PDF_VALUE)
    public LectorFacturas.Leida leer(@RequestBody byte[] pdf) {
        return lector.leer(pdf);
    }

    @PostMapping("/alertas/{id}/explicacion")
    public Map<String, String> explicar(@PathVariable long id) {
        return Map.of("texto", explicador.explicar(alertas.listar().stream().filter(a -> a.id() == id).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no hay una alerta con ese id"))));
    }
}
