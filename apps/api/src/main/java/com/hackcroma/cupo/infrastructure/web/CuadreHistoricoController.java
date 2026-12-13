package com.hackcroma.cupo.infrastructure.web;

import com.hackcroma.cupo.application.CuadreHistorico;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Cuadre a cualquier fecha: {@code GET /cupo/cuadre?fecha=2026-12-12T10:30} (hora de Bogotá). Sin fecha, ahora, y da
 * lo mismo que {@code GET /cuadre}. Solo lectura. Una fecha mal escrita o futura da 400.
 */
@RestController
public class CuadreHistoricoController {

    private final CuadreHistorico historia;

    public CuadreHistoricoController(CuadreHistorico historia) {
        this.historia = historia;
    }

    @GetMapping("/cupo/cuadre")
    public CuadreHistorico.Foto cuadre(@RequestParam(required = false) String fecha) {
        return historia.en(CuadreHistorico.leerFecha(fecha, historia.ahora()));
    }
}
