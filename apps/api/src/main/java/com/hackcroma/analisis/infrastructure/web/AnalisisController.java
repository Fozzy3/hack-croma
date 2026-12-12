package com.hackcroma.analisis.infrastructure.web;

import com.hackcroma.analisis.AnalisisModule;
import com.hackcroma.analisis.application.AnalisisService;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * R10 y R11: lo mismo para la página, la extensión de SECOP y cualquier otra entidad que se conecte.
 * Solo lectura. Si el warehouse no está configurado o no responde, 503.
 */
@RestController
@RequestMapping("/analisis")
@AnalisisModule
public class AnalisisController {

    private final AnalisisService analisis;

    public AnalisisController(AnalisisService analisis) {
        this.analisis = analisis;
    }

    @GetMapping("/estado")
    public Map<String, Object> estado() {
        return analisis.estado();
    }

    @GetMapping("/contratos/{id}")
    public Map<String, Object> contrato(@PathVariable String id) {
        return analisis.contrato(id).orElseThrow(() -> noEsta("no hay datos del contrato " + id));
    }

    @GetMapping("/proveedores/{nit}")
    public Map<String, Object> proveedor(@PathVariable String nit) {
        return analisis.proveedor(nit).orElseThrow(() -> noEsta("sin datos del proveedor " + nit + " en SECOP"));
    }

    @GetMapping("/avisos/{codigo}")
    public Map<String, Object> aviso(@PathVariable String codigo) {
        return analisis.aviso(codigo);
    }

    @GetMapping("/buscar")
    public List<Map<String, Object>> buscar(@RequestParam String q) {
        return analisis.buscar(q);
    }

    @GetMapping("/sismo")
    public Map<String, Object> sismo(@RequestParam(required = false) String departamento,
                                     @RequestParam(defaultValue = "50") int limit,
                                     @RequestParam(defaultValue = "0") int offset) {
        return analisis.sismo(departamento, limit, offset);
    }

    @GetMapping("/cufe/{cufe}")
    public Map<String, Object> cufe(@PathVariable String cufe) {
        return analisis.cufe(cufe);
    }

    @GetMapping("/precios")
    public List<Map<String, Object>> precios(@RequestParam String item, @RequestParam(required = false) String unidad) {
        return analisis.precios(item, unidad);
    }

    private static ResponseStatusException noEsta(String msg) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, msg);
    }
}
