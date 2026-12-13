package com.hackcroma.radar.infrastructure.web;

import com.hackcroma.radar.RadarModule;
import com.hackcroma.radar.application.RadarService;
import com.hackcroma.radar.application.RadarService.Enlaces;
import com.hackcroma.radar.application.RadarService.Entrega;
import com.hackcroma.radar.application.RadarService.Recibo;
import com.hackcroma.radar.domain.CodigoQr;
import com.hackcroma.radar.domain.Foto;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Radar ciudadano (docs/radar-ciudadano.md).
 *
 * <ul>
 *   <li>Funcionarios (`X-Rol`, que RolesConfig no mira en los GET, por eso se revisa aquí): el QR de cada asignación
 *   aceptada para imprimir, en PNG o SVG, y sus enlaces. Llevan el token: no son públicos.</li>
 *   <li>Comunidad, sin sesión: `GET /entregas/confirmar/{token}` dice qué entrega es y `POST` la responde. Desde el bot
 *   va con `X-Veeduria-Token` y la huella del chat; desde la web, sin nada.</li>
 *   <li>Supervisor: la foto ya limpia y el resumen por asignación.</li>
 * </ul>
 */
@RestController
@RequestMapping("/entregas")
@RadarModule
public class RadarController {

    private static final List<String> FUNCIONARIOS = List.of("coordinador", "ordenador", "supervisor", "tesorero");
    static final String HEADER_BOT = "X-Veeduria-Token";

    private final RadarService radar;
    private final byte[] tokenBot;

    public RadarController(RadarService radar, @Value("${veeduria.token:}") String tokenBot) {
        this.radar = radar;
        this.tokenBot = tokenBot == null ? new byte[0] : tokenBot.strip().getBytes(StandardCharsets.UTF_8);
    }

    // ─── Funcionarios ───

    @GetMapping("/qr/{asignacionId}")
    public Enlaces enlaces(@PathVariable long asignacionId, @RequestHeader(value = "X-Rol", required = false) String rol) {
        exigir(rol, FUNCIONARIOS);
        return radar.enlaces(asignacionId);
    }

    @GetMapping(value = "/qr/{asignacionId}.png", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> png(@PathVariable long asignacionId, @RequestHeader(value = "X-Rol", required = false) String rol) {
        exigir(rol, FUNCIONARIOS);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.IMAGE_PNG)
                .body(CodigoQr.png(radar.enlaces(asignacionId).web()));
    }

    @GetMapping(value = "/qr/{asignacionId}.svg", produces = "image/svg+xml")
    public ResponseEntity<String> svg(@PathVariable long asignacionId, @RequestHeader(value = "X-Rol", required = false) String rol) {
        exigir(rol, FUNCIONARIOS);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType("image/svg+xml"))
                .body(CodigoQr.svg(radar.enlaces(asignacionId).web()));
    }

    @PostMapping("/qr/{asignacionId}/rotar")
    public Enlaces rotar(@PathVariable long asignacionId, @RequestHeader(value = "X-Rol", required = false) String rol) {
        exigir(rol, List.of("coordinador", "supervisor"));
        return radar.rotar(asignacionId, rol);
    }

    @GetMapping("/radar")
    public List<Map<String, Object>> resumen() {
        return radar.resumen();
    }

    /** Solo el supervisor: una foto del lugar puede mostrar personas o la fachada de una casa. Nunca el original. */
    @GetMapping("/fotos/{id}")
    public ResponseEntity<byte[]> foto(@PathVariable long id, @RequestHeader(value = "X-Rol", required = false) String rol) {
        exigir(rol, List.of("supervisor"));
        Foto.Limpia f = radar.foto(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "no existe esa foto"));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType(f.tipo()))
                .header("X-Content-Type-Options", "nosniff").body(f.bytes());
    }

    // ─── Comunidad ───

    @GetMapping("/confirmar/{token}")
    public ResponseEntity<Entrega> leer(@PathVariable String token, HttpServletRequest pedido,
                                        @RequestHeader(value = HEADER_BOT, required = false) String bot) {
        String ip = desdeBot(bot) ? null : pedido.getRemoteAddr();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(radar.leer(token, ip));
    }

    /**
     * `respuesta`: llego, no_llego o incompleto. `foto`: opcional, JPEG o PNG en base64 (máximo 700 KB). `respondente`:
     * solo el bot, la huella del chat.
     */
    public record Respuesta(String respuesta, String foto, String respondente) {
    }

    @PostMapping("/confirmar/{token}")
    @ResponseStatus(HttpStatus.CREATED)
    public Recibo responder(@PathVariable String token, @RequestBody Respuesta r, HttpServletRequest pedido,
                            @RequestHeader(value = HEADER_BOT, required = false) String bot) {
        boolean desdeBot = desdeBot(bot);
        byte[] foto = null;
        if (r.foto() != null && !r.foto().isBlank()) {
            String b64 = r.foto().strip();
            // Acepta también un data URL («data:image/jpeg;base64,…») como lo arma el navegador.
            int coma = b64.startsWith("data:") ? b64.indexOf(',') : -1;
            try {
                foto = Base64.getDecoder().decode(coma >= 0 ? b64.substring(coma + 1) : b64);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("la foto no viene en base64");
            }
        }
        String ip = pedido.getRemoteAddr();
        return desdeBot
                ? radar.responder(token, r.respuesta(), "telegram", r.respondente(), foto, null)
                : radar.responder(token, r.respuesta(), "web", ip, foto, ip);
    }

    /** Tiempo constante, como ApiTokenFilter. Un header que no coincide es un error, no un pedido de la web. */
    private boolean desdeBot(String bot) {
        if (bot == null) {
            return false;
        }
        if (tokenBot.length == 0 || !MessageDigest.isEqual(tokenBot, bot.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "no coincide el header " + HEADER_BOT);
        }
        return true;
    }

    private static void exigir(String rol, List<String> roles) {
        if (rol == null || !roles.contains(rol)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "eso lo pide el rol " + String.join(" o ", roles));
        }
    }
}
