package com.hackcroma.shared.web;

import com.hackcroma.shared.Identidad;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** La sesión vista desde la API. Sin proxy (en local) responde sin correo y el front no pide login. */
@RestController
public class YoController {

    public record Yo(String correo, boolean demo) {
    }

    @GetMapping("/yo")
    public Yo yo() {
        String correo = Identidad.actual().orElse(null);
        return new Yo(correo, Identidad.DEMO.equals(correo));
    }
}
