package com.hackcroma.colusion.infrastructure.web;

import com.hackcroma.colusion.application.ColusionService;
import com.hackcroma.colusion.application.ColusionService.Comparacion;
import com.hackcroma.colusion.domain.Colusion;
import com.hackcroma.colusion.domain.Cotizacion;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Con `X-Rol` la comparación se guarda y se sella en la cadena (responde también `id` y `huella`).
 * Sin `X-Rol` solo analiza y responde, como antes.
 */
@RestController
public class ColusionController {

    private final ColusionService colusiones;

    public ColusionController(ColusionService colusiones) {
        this.colusiones = colusiones;
    }

    @PostMapping("/analisis/colusion")
    public Object analizar(@RequestBody List<Cotizacion> cotizaciones,
                           @RequestHeader(value = "X-Rol", required = false) String rol) {
        if (rol == null || rol.isBlank()) {
            return Colusion.analizar(cotizaciones);
        }
        return colusiones.comparar(cotizaciones, rol);
    }

    @GetMapping("/analisis/colusion")
    public List<Comparacion> listar() {
        return colusiones.listar();
    }

    @GetMapping("/analisis/colusion/asignacion/{id}")
    public Comparacion deAsignacion(@PathVariable long id) {
        return colusiones.deAsignacion(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "esa asignación no trae cotizaciones comparadas"));
    }
}
