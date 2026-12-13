package com.hackcroma.colusion.infrastructure.web;

import com.hackcroma.colusion.application.RedService;
import com.hackcroma.colusion.domain.Red;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Red de proveedores de una empresa, hasta dos saltos: `GET /analisis/red?nit=900123456&unspsc=24`. Solo lectura; no
 * guarda nada. `unspsc` es opcional (lo que se compra ahora). Funciona sin warehouse ni Croma: responde lo que haya.
 */
@RestController
public class RedController {

    private final RedService red;

    public RedController(RedService red) {
        this.red = red;
    }

    @GetMapping("/analisis/red")
    public Red red(@RequestParam String nit, @RequestParam(required = false) String unspsc) {
        return red.red(nit, unspsc);
    }
}
