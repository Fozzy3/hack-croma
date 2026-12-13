package com.hackcroma.veeduria.infrastructure.web;

import com.hackcroma.shared.KAnonimato;
import com.hackcroma.veeduria.VeeduriaModule;
import com.hackcroma.veeduria.application.VeeduriaService;
import com.hackcroma.veeduria.application.VeeduriaService.Pedido;
import com.hackcroma.veeduria.application.VeeduriaService.Recibo;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

/**
 * Veeduría ciudadana. El POST lo llama el bot (Telegram hoy, WhatsApp mañana), no la web ni un rol: va con
 * el token de servicio `X-Veeduria-Token` (VEEDURIA_TOKEN). Sin token configurado, responde 503.
 * Las lecturas son agregados sin datos personales y quedan abiertas, como el resto de GET. Sus conteos pasan por
 * k-anonimato ({@link KAnonimato}): de 1 a 4 reportes o vecinos salen como «<5».
 */
@RestController
@RequestMapping("/veeduria")
@VeeduriaModule
public class VeeduriaController {

    static final String HEADER = "X-Veeduria-Token";

    private final VeeduriaService veeduria;
    private final byte[] token;

    public VeeduriaController(VeeduriaService veeduria, @Value("${veeduria.token:}") String token) {
        this.veeduria = veeduria;
        this.token = token == null ? new byte[0] : token.strip().getBytes(StandardCharsets.UTF_8);
    }

    @PostMapping("/reportes")
    @ResponseStatus(HttpStatus.CREATED)
    public Recibo reportar(@RequestBody Pedido pedido, @RequestHeader(value = HEADER, required = false) String recibido) {
        if (token.length == 0) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "la veeduría no tiene VEEDURIA_TOKEN configurado");
        }
        // Tiempo constante, como ApiTokenFilter.
        if (recibido == null || !MessageDigest.isEqual(token, recibido.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "falta o no coincide el header " + HEADER);
        }
        return veeduria.reportar(pedido);
    }

    @GetMapping("/alertas")
    public List<Map<String, Object>> alertas() {
        return veeduria.alertas().stream().map(a -> KAnonimato.suprimir(new LinkedHashMap<>(a), "reportes", "vecinos")).toList();
    }

    @GetMapping("/municipios")
    public List<Map<String, Object>> municipios() {
        return veeduria.porMunicipio().stream().map(VeeduriaController::publico).toList();
    }

    /** El total de reportes se publica, así que los tipos van como grupo: ninguno se despeja restando. */
    private static Map<String, Object> publico(Map<String, Object> m) {
        Map<String, Object> fila = KAnonimato.suprimir(new LinkedHashMap<>(m), "reportes", "vecinos");
        Object tipos = fila.get("tipos");
        if (tipos instanceof JsonNode nodo && nodo.isObject()) {
            List<String> claves = new ArrayList<>();
            List<Long> cuentas = new ArrayList<>();
            nodo.properties().forEach(e -> {
                claves.add(e.getKey());
                cuentas.add(e.getValue().asLong());
            });
            List<Object> celdas = KAnonimato.grupo(cuentas);
            Map<String, Object> salida = new LinkedHashMap<>();
            for (int i = 0; i < claves.size(); i++) {
                salida.put(claves.get(i), celdas.get(i));
            }
            fila.put("tipos", salida);
        }
        return fila;
    }
}
