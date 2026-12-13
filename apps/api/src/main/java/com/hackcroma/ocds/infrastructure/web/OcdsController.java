package com.hackcroma.ocds.infrastructure.web;

import com.hackcroma.ocds.application.OcdsService;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Contratos y pagos en OCDS 1.1, el estándar de contratación abierta. Solo lectura. */
@RestController
public class OcdsController {

    private final OcdsService ocds;

    public OcdsController(OcdsService ocds) {
        this.ocds = ocds;
    }

    @GetMapping(value = "/ocds", produces = "application/json")
    public Map<String, Object> paquete() {
        return ocds.paquete(ServletUriComponentsBuilder.fromCurrentRequestUri().replaceQuery(null).toUriString());
    }
}
