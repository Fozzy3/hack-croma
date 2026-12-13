package com.hackcroma.llamadas.infrastructure.web;

import com.hackcroma.llamadas.application.LlamadaRealService;
import com.hackcroma.llamadas.application.SorteoService;
import com.hackcroma.llamadas.domain.LlamadaReal;
import com.hackcroma.llamadas.domain.Sorteo;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Golpe 3: el sorteo verificable de a quién llamar y la llamada telefónica real. Ver docs/llamada.md.
 * Como en RolesConfig, `X-Rol` no autentica: dice quién queda en la auditoría.
 */
@RestController
public class VerificacionController {

    private final SorteoService sorteos;
    private final LlamadaRealService reales;

    public VerificacionController(SorteoService sorteos, LlamadaRealService reales) {
        this.sorteos = sorteos;
        this.reales = reales;
    }

    /** La regla vigente y los últimos sorteos, con su prueba. */
    @GetMapping("/llamadas/sorteos")
    public Map<String, Object> sorteos() {
        return Map.of("regla", sorteos.regla().texto(), "sorteos", sorteos.listar());
    }

    @GetMapping("/llamadas/sorteos/{id}")
    public Sorteo sorteo(@PathVariable long id) {
        return sorteos.buscar(id);
    }

    @PostMapping("/llamadas/sorteos")
    @ResponseStatus(HttpStatus.CREATED)
    public Sorteo comprometer(@RequestHeader("X-Rol") String rol) {
        exigir(rol, "coordinador");
        return sorteos.comprometer(rol);
    }

    /** Lo revela el revisor, no quien sorteó: otra persona ve la semilla por primera vez. */
    @PostMapping("/llamadas/sorteos/{id}/revelar")
    public Sorteo revelar(@PathVariable long id, @RequestHeader("X-Rol") String rol) {
        exigir(rol, "revisor");
        return sorteos.revelar(id, rol);
    }

    @GetMapping("/llamadas/reales")
    public Map<String, Object> reales() {
        return Map.of("activa", reales.activa(), "llamadas", reales.listar());
    }

    /** Marca de verdad. 503 si las llamadas reales están apagadas. */
    @PostMapping("/llamadas/reales")
    @ResponseStatus(HttpStatus.CREATED)
    public LlamadaReal llamar(@RequestBody SolicitudLlamada s, @RequestHeader("X-Rol") String rol) {
        exigir(rol, "coordinador");
        return reales.llamar(s.telefono(), s.llamadaId(), s.nombre(), rol);
    }

    /** Consulta al proveedor si sigue en curso. */
    @GetMapping("/llamadas/reales/{id}")
    public LlamadaReal real(@PathVariable long id) {
        return reales.consultar(id);
    }

    /** Webhook post-llamada de ElevenLabs. Sin firma válida, 401. */
    @PostMapping("/llamadas/reales/webhook")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void webhook(@RequestBody String cuerpo,
                        @RequestHeader(value = "ElevenLabs-Signature", required = false) String firma) {
        if (!reales.avisar(cuerpo, firma)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "firma inválida");
        }
    }

    private static void exigir(String rol, String... permitidos) {
        if (!List.of(permitidos).contains(rol)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "eso lo hace el rol %s y estás como %s"
                    .formatted(String.join(" o ", permitidos), rol));
        }
    }

    /** `llamadaId`, opcional: la llamada en vivo de una ronda que esta llamada contesta. `nombre` no se guarda. */
    public record SolicitudLlamada(String telefono, Long llamadaId, String nombre) {
    }
}
