package com.hackcroma.shared.web;

import com.hackcroma.shared.Identidad;
import com.hackcroma.shared.modo.CargosReales;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** La sesión vista desde la API. Sin proxy (en local) responde sin correo y el front no pide login. */
@RestController
public class YoController {

    /** `cargo`: el que tiene ese correo con datos reales. Nulo: en la demo se elige en la página y con datos reales solo lee. */
    public record Yo(String correo, boolean demo, String cargo) {
    }

    private final CargosReales cargos;

    public YoController(CargosReales cargos) {
        this.cargos = cargos;
    }

    @GetMapping("/yo")
    public Yo yo() {
        String correo = Identidad.actual().orElse(null);
        return new Yo(correo, Identidad.DEMO.equals(correo), cargos.actual().orElse(null));
    }
}
