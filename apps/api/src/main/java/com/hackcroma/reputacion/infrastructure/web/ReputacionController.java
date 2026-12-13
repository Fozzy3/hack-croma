package com.hackcroma.reputacion.infrastructure.web;

import com.hackcroma.reputacion.application.ReputacionService;
import com.hackcroma.reputacion.application.ReputacionService.Informe;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** La curva de reputación del proveedor, sus eventos y cuánto puede recibir en su próximo contrato. */
@RestController
public class ReputacionController {

    private final ReputacionService reputacion;

    public ReputacionController(ReputacionService reputacion) {
        this.reputacion = reputacion;
    }

    @GetMapping("/proveedores/{nit}/reputacion")
    public Informe informe(@PathVariable String nit) {
        return reputacion.informe(nit);
    }

    /** Solo el supervisor: devuelve a 50 a un proveedor en estado crítico. */
    @PostMapping("/proveedores/{nit}/reputacion/rehabilitar")
    public Informe rehabilitar(@PathVariable String nit, @RequestBody Motivo m, @RequestHeader("X-Rol") String rol) {
        return reputacion.rehabilitar(nit, m.motivo(), rol);
    }

    public record Motivo(String motivo) {
    }
}
