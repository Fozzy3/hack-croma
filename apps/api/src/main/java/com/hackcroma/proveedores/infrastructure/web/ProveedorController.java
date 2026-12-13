package com.hackcroma.proveedores.infrastructure.web;

import com.hackcroma.proveedores.application.ProveedorService;
import com.hackcroma.proveedores.application.ProveedorService.Politica;
import com.hackcroma.proveedores.domain.Proveedor;
import com.hackcroma.proveedores.domain.SolicitudProveedor;
import com.hackcroma.shared.modo.ModoDatos;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Inscripción de proveedores y la política para los que se inscriben después de la fecha de corte. */
@RestController
@RequestMapping("/proveedores")
public class ProveedorController {

    private final ProveedorService proveedores;
    private final ModoDatos modo;

    public ProveedorController(ProveedorService proveedores, ModoDatos modo) {
        this.proveedores = proveedores;
        this.modo = modo;
    }

    @GetMapping
    public List<Proveedor> listar() {
        return proveedores.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Proveedor inscribir(@RequestBody SolicitudProveedor s, @RequestHeader("X-Rol") String rol) {
        modo.sinEmpresasFicticias(s.nit());
        return proveedores.inscribir(s, rol);
    }

    @GetMapping("/politica")
    public Politica politica() {
        return proveedores.politica();
    }

    @PostMapping("/politica")
    public Politica fijarPolitica(@RequestBody Politica p, @RequestHeader("X-Rol") String rol) {
        proveedores.fijarPolitica(p.fechaCorte(), p.maximoTardio(), rol);
        return proveedores.politica();
    }
}
