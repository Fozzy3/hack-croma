package com.hackcroma.demo.infrastructure.web;

import com.hackcroma.demo.DemoModule;
import com.hackcroma.demo.application.VozDeLaComunidad;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tres respuestas malas de las familias bajan el cupo del proveedor antes de su próximo
 * contrato. Corre en un simulacro que se revierte; cualquier rol puede correrlo. Se apaga con MODULE_DEMO=false.
 */
@RestController
@DemoModule
public class VozDeLaComunidadController {

    private final VozDeLaComunidad demo;

    public VozDeLaComunidadController(VozDeLaComunidad demo) {
        this.demo = demo;
    }

    @PostMapping("/demo/reputacion")
    public VozDeLaComunidad.Resultado correr() {
        return demo.correr();
    }
}
