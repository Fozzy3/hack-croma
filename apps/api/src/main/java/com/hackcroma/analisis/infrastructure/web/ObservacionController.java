package com.hackcroma.analisis.infrastructure.web;

import com.hackcroma.analisis.AnalisisModule;
import com.hackcroma.analisis.application.ObservacionService;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Modo observación SECOP: señales de fraccionamiento y concentración sobre todos los contratos del warehouse. No
 * bloquea nada; el control preventivo es el del cupo y las facturas. Solo lectura, se guarda una hora. Sin warehouse,
 * 503; con un departamento mal escrito, 400.
 */
@RestController
@RequestMapping("/analisis")
@AnalisisModule
public class ObservacionController {

    private final ObservacionService observacion;

    public ObservacionController(ObservacionService observacion) {
        this.observacion = observacion;
    }

    @GetMapping("/observacion")
    public Map<String, Object> observacion(@RequestParam(required = false) String departamento,
                                           @RequestParam(defaultValue = "20") int limit) {
        return observacion.observar(departamento, limit);
    }
}
