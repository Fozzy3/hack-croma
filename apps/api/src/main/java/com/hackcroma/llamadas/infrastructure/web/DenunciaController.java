package com.hackcroma.llamadas.infrastructure.web;

import com.hackcroma.llamadas.application.DenunciaService;
import com.hackcroma.llamadas.domain.Denuncia;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Denuncia asistida (docs/llamada.md): orientación y borrador cuando la familia dice que no recibió o recibió menos.
 * Solo lectura: el borrador nunca se envía desde aquí.
 */
@RestController
public class DenunciaController {

    private final DenunciaService denuncias;

    public DenunciaController(DenunciaService denuncias) {
        this.denuncias = denuncias;
    }

    @GetMapping("/llamadas/{id}/denuncia")
    public Denuncia.Borrador denuncia(@PathVariable long id) {
        return denuncias.preparar(id);
    }
}
