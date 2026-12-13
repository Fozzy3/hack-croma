package com.hackcroma.demo.infrastructure.web;

import com.hackcroma.demo.DemoModule;
import com.hackcroma.demo.application.AtaqueService;
import com.hackcroma.demo.domain.Ataque;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * «Ataca el sistema» para el jurado. Cualquier rol puede correrlo: todo pasa en un simulacro que se revierte, así que
 * no cambia los datos de la emergencia ni la auditoría real. Se apaga con MODULE_DEMO=false.
 */
@RestController
@DemoModule
public class AtaqueController {

    private final AtaqueService ataques;

    public AtaqueController(AtaqueService ataques) {
        this.ataques = ataques;
    }

    @GetMapping("/demo/ataques")
    public List<Ataque> listar() {
        return AtaqueService.CATALOGO;
    }

    @PostMapping("/demo/ataques/{numero}")
    public Ataque.Resultado atacar(@PathVariable int numero) {
        return ataques.atacar(numero);
    }
}
