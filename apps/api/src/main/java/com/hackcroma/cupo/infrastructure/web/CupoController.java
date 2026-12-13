package com.hackcroma.cupo.infrastructure.web;

import com.hackcroma.cupo.application.CupoService;
import com.hackcroma.cupo.domain.MetricaReto;
import com.hackcroma.cupo.domain.Asignacion;
import com.hackcroma.cupo.domain.Cuadre;
import com.hackcroma.cupo.domain.ReglaIncumplida;
import com.hackcroma.cupo.domain.SolicitudAsignacion;
import com.hackcroma.reputacion.application.ReputacionService;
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

/** `X-Rol` es el rol que elige la persona en la demo: queda en la auditoría, pero no autentica. */
@RestController
public class CupoController {

    private static final String ROL = "X-Rol";

    private final CupoService cupo;

    /** El texto de P3. Por campo, para no cambiar el constructor (las pruebas lo arman a mano). */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private ReputacionService reputacion;

    /** El radar de intentos frenados: cuenta las que quedan en revisión. Los bloqueos los cuenta ApiErrorHandler. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.hackcroma.alertas.application.IntentosBloqueados intentos;

    public CupoController(CupoService cupo) {
        this.cupo = cupo;
    }

    /** La métrica de éxito del reto, al instante: % del gasto con proveedor validado, rubro, factura y recibido. */
    @GetMapping("/metricas/reto")
    public MetricaReto metricaReto() {
        return cupo.metricaReto();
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
    public Cuadre retirar(@PathVariable long id, @RequestBody Retiro r, @RequestHeader(ROL) String rol) {
        cupo.retirar(id, r.valor(), r.motivo(), rol);
        return cupo.cuadre();
    }

    @PostMapping("/compromisos/{id}/verificar")
    public Cuadre verificar(@PathVariable long id, @RequestHeader(ROL) String rol) {
        cupo.verificar(id, rol);
        return cupo.cuadre();
    }

    @PostMapping("/asignaciones/{id}/anular")
    public Cuadre anular(@PathVariable long id, @RequestBody Motivo m, @RequestHeader(ROL) String rol) {
        cupo.anular(id, m.motivo(), rol);
        return cupo.cuadre();
    }

    @PostMapping("/rubros")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> crearRubro(@RequestBody NuevoRubro r, @RequestHeader(ROL) String rol) {
        return Map.of("id", cupo.crearRubro(r.nombre(), r.porcentajePb(), r.ciiu(), rol));
    }

    @PostMapping("/rubros/mover-puntos")
    public Cuadre moverPuntos(@RequestBody MoverPuntos m, @RequestHeader(ROL) String rol) {
        cupo.moverPuntos(m.origenId(), m.destinoId(), m.puntosPb(), m.motivo(), rol);
        return cupo.cuadre();
    }

    /** 201 si se aceptó o quedó en revisión (lo dice `estado`); 409 si una regla la bloqueó. */
    @PostMapping("/asignaciones")
    @ResponseStatus(HttpStatus.CREATED)
    public Asignacion asignar(@RequestBody SolicitudAsignacion s, @RequestHeader(ROL) String rol) {
        Asignacion a = cupo.asignar(s, rol);
        if (a.regla() == null) {
            if ("revision".equals(a.estado()) && intentos != null) {
                intentos.retencion("asignacion", a.id());
            }
            return a;
        }
        // P3 dice qué reportó la comunidad y cuánto bajó el cupo; las demás, su texto de siempre.
        throw new ReglaIncumplida(a.regla(), "P3".equals(a.regla()) && reputacion != null ? reputacion.mensaje(a.proveedorId())
                : CupoService.mensaje(a.regla()), a.faltante()).sobre("asignacion", a.id());
    }

    public record NuevoActor(String nombre, String tipo) {
    }

    public record NuevoCompromiso(long actorId, long valor, String respaldo) {
    }

    public record NuevoRubro(String nombre, int porcentajePb, String ciiu) {
    }

    public record MoverPuntos(Long origenId, Long destinoId, int puntosPb, String motivo) {
    }

    /** `valor` null retira todo el compromiso. */
    public record Retiro(Long valor, String motivo) {
    }

    public record Motivo(String motivo) {
    }
}
