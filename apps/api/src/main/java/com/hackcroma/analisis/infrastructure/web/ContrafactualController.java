package com.hackcroma.analisis.infrastructure.web;

import com.hackcroma.analisis.AnalisisModule;
import com.hackcroma.analisis.application.ContrafactualService;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Máquina del tiempo del sismo: cuántos contratos reales de SECOP II habrían quedado retenidos para revisión con los
 * controles de la plataforma, y por qué. Solo lectura. Sin warehouse, 503; con una fecha de corte mal escrita, 400.
 */
@RestController
@RequestMapping("/analisis")
@AnalisisModule
public class ContrafactualController {

    private final ContrafactualService contrafactual;

    public ContrafactualController(ContrafactualService contrafactual) {
        this.contrafactual = contrafactual;
    }

    @GetMapping("/contrafactual")
    public Map<String, Object> contrafactual(@RequestParam(required = false) String corte) {
        return contrafactual.calcular(corte);
    }
}
