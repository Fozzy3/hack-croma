package com.hackcroma.colusion.infrastructure.web;

import com.hackcroma.colusion.domain.Colusion;
import com.hackcroma.colusion.domain.Cotizacion;
import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Analiza y responde: no guarda las cotizaciones. */
@RestController
public class ColusionController {

    @PostMapping("/analisis/colusion")
    public Colusion analizar(@RequestBody List<Cotizacion> cotizaciones) {
        return Colusion.analizar(cotizaciones);
    }
}
