package com.hackcroma.llamadas.infrastructure.web;

import com.hackcroma.llamadas.application.LlamadaService;
import com.hackcroma.llamadas.domain.Llamada;
import com.hackcroma.shared.modo.ModoDatos;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** La ronda de llamadas a los beneficiarios, que debe cerrarse antes de pagar una factura. */
@RestController
public class LlamadaController {

    private final LlamadaService llamadas;
    private final ModoDatos modo;

    public LlamadaController(LlamadaService llamadas, ModoDatos modo) {
        this.llamadas = llamadas;
        this.modo = modo;
    }

    @PostMapping("/facturas/{id}/llamadas")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void lanzar(@PathVariable long id, @RequestHeader("X-Rol") String rol,
                       @RequestBody(required = false) Ronda ronda) {
        // Cuatro de las cinco respuestas son simuladas (LlamadaService): con datos reales serían familias inventadas.
        modo.soloEnDemo("la llamada con respuestas simuladas de las familias");
        llamadas.lanzar(id, ronda == null ? null : new LlamadaService.Atributo(ronda.atributoTipo(), ronda.atributo()), rol);
    }

    @PostMapping("/facturas/{id}/llamadas/cerrar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cerrar(@PathVariable long id, @RequestHeader("X-Rol") String rol) {
        llamadas.cerrar(id, rol);
    }

    @GetMapping("/llamadas")
    public List<Llamada> listar() {
        return llamadas.listar();
    }

    /** 204 si no hay ninguna sonando. Con `factura`, solo la de esa factura. */
    @GetMapping("/llamadas/entrante")
    public ResponseEntity<Llamada.Entrante> entrante(@RequestParam(required = false) Long factura) {
        return llamadas.entrante(factura).map(ResponseEntity::ok).orElse(ResponseEntity.noContent().build());
    }

    /**
     * Responde el celular de la demo, sin identificar a la persona. Con beneficiarios reales
     * esto lo debe avisar el proveedor de voz desde su servidor, con firma.
     */
    @PostMapping("/llamadas/{id}/respuesta")
    public ResponseEntity<Pase> responder(@PathVariable long id, @RequestBody Respuesta r) {
        return llamadas.responder(id, new Llamada.Reporte(r.respuesta(), r.cantidad(), r.atributo()))
                .map(p -> ResponseEntity.ok(new Pase(p))).orElse(ResponseEntity.noContent().build());
    }

    /** Solo si no recibió o recibió menos: con él abre su caso en /ciudadania. Se entrega una vez. */
    public record Pase(String pase) {
    }

    /** `cantidad` y `atributo`: lo que dijo que llegó. Con cantidad, el back la compara con la factura. */
    public record Respuesta(String respuesta, Long cantidad, String atributo) {
    }

    /** Opcional: el atributo de la línea de la factura que se va a preguntar (p. ej. marca «Cristal»). */
    public record Ronda(String atributoTipo, String atributo) {
    }
}
