package com.hackcroma.cupo.infrastructure.web;

import com.hackcroma.cupo.application.CupoService;
import com.hackcroma.cupo.domain.Asignacion;
import com.hackcroma.cupo.domain.Cuadre;
import com.hackcroma.cupo.domain.ReglaIncumplida;
import com.hackcroma.cupo.domain.SolicitudAsignacion;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** `X-Rol` es el rol que elige la persona en la demo: queda en la auditoría, pero no autentica. */
@RestController
public class CupoController {

    private static final String ROL = "X-Rol";

    private final CupoService cupo;

    public CupoController(CupoService cupo) {
        this.cupo = cupo;
    }

    @GetMapping("/cuadre")
    public Cuadre cuadre() {
        return cupo.cuadre();
    }

    @GetMapping("/actores")
    public List<Map<String, Object>> actores() {
        return cupo.actores();
    }

    @GetMapping("/compromisos")
    public List<Map<String, Object>> compromisos() {
        return cupo.compromisos();
    }

    @GetMapping("/asignaciones")
    public List<Asignacion> asignaciones() {
        return cupo.asignaciones();
    }

    @PostMapping("/actores")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> crearActor(@RequestBody NuevoActor a, @RequestHeader(ROL) String rol) {
        return Map.of("id", cupo.crearActor(a.nombre(), a.tipo(), rol));
    }

    @PostMapping("/compromisos")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> comprometer(@RequestBody NuevoCompromiso c, @RequestHeader(ROL) String rol) {
        return Map.of("id", cupo.comprometer(c.actorId(), c.valor(), c.respaldo(), rol));
    }

    @PostMapping("/compromisos/{id}/retirar")
    public Cuadre retirar(@PathVariable long id, @RequestBody Motivo m, @RequestHeader(ROL) String rol) {
        cupo.retirar(id, m.motivo(), rol);
        return cupo.cuadre();
    }

    @PostMapping("/rubros")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> crearRubro(@RequestBody NuevoRubro r, @RequestHeader(ROL) String rol) {
        return Map.of("id", cupo.crearRubro(r.nombre(), r.porcentajePb(), rol));
    }

    @PostMapping("/rubros/mover-puntos")
    public Cuadre moverPuntos(@RequestBody MoverPuntos m, @RequestHeader(ROL) String rol) {
        cupo.moverPuntos(m.origenId(), m.destinoId(), m.puntosPb(), m.motivo(), rol);
        return cupo.cuadre();
    }

    @PostMapping("/asignaciones")
    public ResponseEntity<Object> asignar(@RequestBody SolicitudAsignacion s, @RequestHeader(ROL) String rol) {
        Asignacion a = cupo.asignar(s, rol);
        if (a.activa()) {
            return ResponseEntity.status(HttpStatus.CREATED).body(a);
        }
        String mensaje = "C2".equals(a.regla())
                ? "El actor no tiene saldo suficiente en lo que comprometió"
                : "El rubro no tiene cupo suficiente";
        return bloqueo(a.regla(), mensaje, a.faltante());
    }

    @ExceptionHandler(ReglaIncumplida.class)
    ResponseEntity<Object> regla(ReglaIncumplida e) {
        return bloqueo(e.regla(), e.getMessage(), e.faltante());
    }

    /** `error` es el formato común de la API; lo demás es para explicar el bloqueo. */
    private static ResponseEntity<Object> bloqueo(String regla, String mensaje, long faltante) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("error", mensaje, "regla", regla, "faltante", faltante));
    }

    public record NuevoActor(String nombre, String tipo) {
    }

    public record NuevoCompromiso(long actorId, long valor, String respaldo) {
    }

    public record NuevoRubro(String nombre, int porcentajePb) {
    }

    public record MoverPuntos(Long origenId, Long destinoId, int puntosPb, String motivo) {
    }

    public record Motivo(String motivo) {
    }
}
