package com.hackcroma.llamadas.infrastructure.web;

import com.hackcroma.llamadas.application.SorteoService;
import com.hackcroma.llamadas.domain.Sorteo;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * El sorteo verificable de a quién llamar. Ver docs/llamada.md.
 * Como en RolesConfig, `X-Rol` no autentica: dice quién queda en la auditoría.
 */
@RestController
public class VerificacionController {

    private final SorteoService sorteos;

    public VerificacionController(SorteoService sorteos) {
        this.sorteos = sorteos;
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

    /** Lo revela el supervisor, no quien sorteó: otra persona ve la semilla por primera vez. */
    @PostMapping("/llamadas/sorteos/{id}/revelar")
    public Sorteo revelar(@PathVariable long id, @RequestHeader("X-Rol") String rol) {
        exigir(rol, "supervisor");
        return sorteos.revelar(id, rol);
    }

    private static void exigir(String rol, String... permitidos) {
        if (!List.of(permitidos).contains(rol)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "eso lo hace el rol %s y estás como %s"
                    .formatted(String.join(" o ", permitidos), rol));
        }
    }
}
