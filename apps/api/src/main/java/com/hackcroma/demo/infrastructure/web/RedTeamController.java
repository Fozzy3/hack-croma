package com.hackcroma.demo.infrastructure.web;

import com.hackcroma.demo.DemoModule;
import com.hackcroma.demo.application.RedTeamService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * El agente atacante (red team autónomo). Lanzar una ráfaga lo puede quien coordina o quien revisa; las propuestas las
 * resuelve el supervisor. Todo corre en simulacros que se revierten; aquí solo se lee lo que quedó después del rollback:
 * el resumen de cada corrida y la cola de reglas propuestas. Se apaga con MODULE_DEMO=false.
 */
@RestController
@DemoModule
public class RedTeamController {

    private static final List<String> LANZAN = List.of("coordinador", "supervisor");

    private final RedTeamService redTeam;

    public RedTeamController(RedTeamService redTeam) {
        this.redTeam = redTeam;
    }

    /** Arranca la ráfaga en segundo plano: la web la sigue con GET /demo/redteam/{id}. */
    @PostMapping("/demo/redteam")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public RedTeamService.Corrida lanzar(@RequestParam(defaultValue = "50") int n, @RequestParam(required = false) Long semilla,
                                         @RequestHeader(value = "X-Rol", required = false) String rol) {
        if (rol == null || !LANZAN.contains(rol)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "al agente atacante lo lanza el rol coordinador o supervisor");
        }
        return redTeam.lanzar(n, semilla, "manual", rol);
    }

    /** Las últimas corridas, la que está en curso y cuántas propuestas esperan revisión. */
    @GetMapping("/demo/redteam")
    public RedTeamService.Tablero tablero() {
        return redTeam.tablero();
    }

    /** Una corrida y sus intentos desde `desde` (los que ya se vieron no se repiten). */
    @GetMapping("/demo/redteam/{id}")
    public RedTeamService.Vivo corrida(@PathVariable long id, @RequestParam(defaultValue = "0") int desde) {
        return redTeam.vivo(id, desde);
    }

    @GetMapping("/demo/redteam/propuestas")
    public List<RedTeamService.Propuesta> propuestas(@RequestParam(required = false) String estado) {
        return redTeam.propuestas(estado);
    }

    public record Decision(String motivo) {
    }

    @PostMapping("/demo/redteam/propuestas/{id}/aceptar")
    public RedTeamService.Propuesta aceptar(@PathVariable long id, @RequestBody(required = false) Decision d,
                                            @RequestHeader(value = "X-Rol", required = false) String rol) {
        return redTeam.resolver(id, true, d == null ? null : d.motivo(), rol);
    }

    @PostMapping("/demo/redteam/propuestas/{id}/descartar")
    public RedTeamService.Propuesta descartar(@PathVariable long id, @RequestBody(required = false) Decision d,
                                              @RequestHeader(value = "X-Rol", required = false) String rol) {
        return redTeam.resolver(id, false, d == null ? null : d.motivo(), rol);
    }
}
