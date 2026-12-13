package com.hackcroma.facturas.infrastructure.web;

import com.hackcroma.cupo.domain.ReglaIncumplida;
import com.hackcroma.facturas.application.FacturaService;
import com.hackcroma.facturas.domain.Factura;
import com.hackcroma.facturas.domain.SolicitudFactura;
import com.hackcroma.facturas.domain.SolicitudRecibido;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** La factura, de su registro al pago. El servicio guarda la que se bloquea; el 409 sale aquí, ya con la evidencia en la base. */
@RestController
@RequestMapping("/facturas")
public class FacturaController {

    private final FacturaService facturas;

    /** El radar de intentos frenados: cuenta las que quedan en rojo por una alerta. Los bloqueos los cuenta ApiErrorHandler. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.hackcroma.alertas.application.IntentosBloqueados intentos;

    public FacturaController(FacturaService facturas) {
        this.facturas = facturas;
    }

    @GetMapping
    public List<Factura> listar() {
        return facturas.listar();
    }

    /** 201 si se registró, aunque tenga pendientes; 409 si una regla la bloqueó. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Factura registrar(@RequestBody SolicitudFactura s, @RequestHeader("X-Rol") String rol) {
        Factura f = facturas.registrar(s, rol);
        if (f.regla() != null) {
            throw new ReglaIncumplida(f.regla(), FacturaService.mensaje(f.regla()), f.faltante()).sobre("factura", f.id());
        }
        if ("rojo".equals(f.nivel()) && intentos != null) {
            intentos.retencion("factura", f.id());
        }
        return f;
    }

    @PostMapping("/{id}/recibido")
    public Factura recibir(@PathVariable long id, @RequestBody SolicitudRecibido s, @RequestHeader("X-Rol") String rol) {
        return facturas.recibir(id, s, rol);
    }

    @PostMapping("/{id}/pagar")
    public Factura pagar(@PathVariable long id, @RequestHeader("X-Rol") String rol) {
        return facturas.pagar(id, rol);
    }
}
