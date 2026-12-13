package com.hackcroma.ciudadania.infrastructure.web;

import com.hackcroma.ciudadania.application.CiudadaniaService;
import com.hackcroma.ciudadania.application.CiudadaniaService.Caso;
import com.hackcroma.ciudadania.application.CiudadaniaService.Cuenta;
import com.hackcroma.ciudadania.application.CiudadaniaService.Entrada;
import com.hackcroma.ciudadania.application.CiudadaniaService.Presentacion;
import com.hackcroma.ciudadania.application.CiudadaniaService.Solicitud;
import com.hackcroma.ciudadania.domain.Ruta;
import com.hackcroma.veeduria.application.VeeduriaService;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Rol Ciudadanía (docs/ciudadania.md). No usa X-Rol: con datos reales manda el correo de la sesión de Google y en la demo
 * la clave personal de `X-Ciudadano`. Las rutas y el resumen son públicos; lo demás es solo de su dueño.
 */
@RestController
@RequestMapping("/ciudadania")
public class CiudadaniaController {

    private static final String CLAVE = "X-Ciudadano";

    private final CiudadaniaService ciudadania;

    public CiudadaniaController(CiudadaniaService ciudadania) {
        this.ciudadania = ciudadania;
    }

    public record RutaInfo(String codigo, String nombre, String para, List<String> requisitos, String plazo, String donde,
                           List<Ruta.Fuente> fuentes) {
    }

    public record Orientacion(Ruta.Consejo consejo, List<RutaInfo> rutas, List<Ruta.Contacto> personas, String aviso) {
    }

    @GetMapping("/rutas")
    public Orientacion rutas(@RequestParam(defaultValue = "false") boolean urgente,
                             @RequestParam(defaultValue = "false") boolean vencida,
                             @RequestParam(defaultValue = "false") boolean colectivo) {
        return new Orientacion(Ruta.aconsejar(urgente, vencida, colectivo), Arrays.stream(Ruta.values())
                .map(r -> new RutaInfo(r.codigo(), r.nombre, r.para, r.requisitos, r.plazo, r.donde, r.fuentes)).toList(),
                Ruta.PERSONAS, Ruta.AVISO);
    }

    @GetMapping("/resumen")
    public Map<String, Object> resumen() {
        return ciudadania.resumen();
    }

    @PostMapping("/demo")
    @ResponseStatus(HttpStatus.CREATED)
    public Entrada demo() {
        return ciudadania.entrarDemo();
    }

    public record Pase(String pase) {
    }

    @PostMapping("/entrar")
    public Entrada entrar(@RequestBody Pase p, @RequestHeader(value = CLAVE, required = false) String clave) {
        return ciudadania.entrarConPase(p.pase(), clave);
    }

    @PostMapping("/persona")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void persona(@RequestBody Pase p) {
        ciudadania.pedirPersona(p.pase());
    }

    @GetMapping("/yo")
    public ResponseEntity<Cuenta> yo(@RequestHeader(value = CLAVE, required = false) String clave) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ciudadania.cuenta(ciudadania.dueno(clave)));
    }

    @DeleteMapping("/yo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void olvidar(@RequestHeader(value = CLAVE, required = false) String clave) {
        ciudadania.olvidar(ciudadania.dueno(clave));
    }

    public record Codigo(String codigo) {
    }

    @PostMapping("/ayudas")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void ayuda(@RequestBody Codigo c, @RequestHeader(value = CLAVE, required = false) String clave) {
        ciudadania.agregarAyuda(ciudadania.dueno(clave), c.codigo());
    }

    public record Novedad(String texto, String municipio) {
    }

    @PostMapping("/novedades")
    @ResponseStatus(HttpStatus.CREATED)
    public VeeduriaService.Recibo novedad(@RequestBody Novedad n, @RequestHeader(value = CLAVE, required = false) String clave) {
        return ciudadania.reportar(ciudadania.dueno(clave), n.texto(), n.municipio());
    }

    @PostMapping("/casos")
    @ResponseStatus(HttpStatus.CREATED)
    public Caso abrir(@RequestBody Solicitud s, @RequestHeader(value = CLAVE, required = false) String clave) {
        return ciudadania.abrir(ciudadania.dueno(clave), s);
    }

    @GetMapping("/casos/{numero}")
    public ResponseEntity<Caso> caso(@PathVariable String numero, @RequestHeader(value = CLAVE, required = false) String clave) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ciudadania.caso(ciudadania.dueno(clave), numero));
    }

    @PutMapping("/casos/{numero}")
    public Caso corregir(@PathVariable String numero, @RequestBody Solicitud s,
                         @RequestHeader(value = CLAVE, required = false) String clave) {
        return ciudadania.corregir(ciudadania.dueno(clave), numero, s);
    }

    /** La huella SHA-256 del texto que la persona leyó. */
    public record Autorizacion(String huella) {
    }

    @PostMapping("/casos/{numero}/autorizar")
    public Caso autorizar(@PathVariable String numero, @RequestBody Autorizacion a,
                          @RequestHeader(value = CLAVE, required = false) String clave) {
        return ciudadania.autorizar(ciudadania.dueno(clave), numero, a.huella());
    }

    @PostMapping("/casos/{numero}/presentado")
    public Caso presentado(@PathVariable String numero, @RequestBody Presentacion p,
                           @RequestHeader(value = CLAVE, required = false) String clave) {
        return ciudadania.presentado(ciudadania.dueno(clave), numero, p);
    }

    @PostMapping("/casos/{numero}/respondido")
    public Caso respondido(@PathVariable String numero, @RequestHeader(value = CLAVE, required = false) String clave) {
        return ciudadania.respondido(ciudadania.dueno(clave), numero);
    }

    @PostMapping("/casos/{numero}/cerrar")
    public Caso cerrar(@PathVariable String numero, @RequestHeader(value = CLAVE, required = false) String clave) {
        return ciudadania.cerrar(ciudadania.dueno(clave), numero);
    }

    @GetMapping("/casos/{numero}/documento.pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable String numero, @RequestHeader(value = CLAVE, required = false) String clave) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PDF)
                .header("Content-Disposition", "attachment; filename=\"" + (numero.matches("KC-\\d{4}-\\d{4}") ? numero : "caso") + ".pdf\"")
                .body(ciudadania.pdf(ciudadania.dueno(clave), numero));
    }
}
