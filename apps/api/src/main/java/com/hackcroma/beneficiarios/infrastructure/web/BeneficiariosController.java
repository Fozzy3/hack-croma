package com.hackcroma.beneficiarios.infrastructure.web;

import com.hackcroma.beneficiarios.BeneficiariosModule;
import com.hackcroma.beneficiarios.application.BeneficiariosService;
import com.hackcroma.beneficiarios.application.DemoBeneficiarios;
import com.hackcroma.beneficiarios.domain.Cobertura;
import com.hackcroma.beneficiarios.domain.Entregas;
import com.hackcroma.beneficiarios.domain.Entregas.Alerta;
import com.hackcroma.beneficiarios.domain.Entregas.Lote;
import com.hackcroma.beneficiarios.domain.Entregas.Registro;
import com.hackcroma.beneficiarios.domain.Entregas.SolicitudLote;
import com.hackcroma.beneficiarios.domain.Entregas.Zona;
import com.hackcroma.shared.modo.ModoDatos;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Entregas de ayuda de todos los actores, con el hogar seudonimizado. Ninguna respuesta trae
 * seudónimos: solo conteos, actores y lugares. Ver docs/beneficiarios.md.
 */
@RestController
@RequestMapping("/beneficiarios")
@BeneficiariosModule
public class BeneficiariosController {

    private static final Set<String> CAMPOS_LOTE = Set.of("actorId", "entregas");
    private static final Set<String> CAMPOS_ENTREGA = Set.of("tipo", "divipola", "municipio", "zona", "fecha", "beneficiario");

    private final BeneficiariosService servicio;
    private final DemoBeneficiarios demo;
    private final ObjectMapper json;
    private final ModoDatos modo;

    public BeneficiariosController(BeneficiariosService servicio, DemoBeneficiarios demo, ObjectMapper json, ModoDatos modo) {
        this.servicio = servicio;
        this.demo = demo;
        this.json = json;
        this.modo = modo;
    }

    /** Lo que la página necesita para armar el formulario. */
    @GetMapping("/config")
    public Map<String, Object> config() {
        return Map.of("tipos", Entregas.TIPOS, "ventanaDias", servicio.ventanaDias(),
                "maximoPorLote", BeneficiariosService.MAXIMO_POR_LOTE,
                "umbrales", Map.of("deMenos", Cobertura.DE_MENOS, "deMas", Cobertura.DE_MAS));
    }

    /** `beneficiario` = HMAC-SHA256(sal compartida, cédula normalizada) en hex. La cédula nunca viaja. */
    @PostMapping("/entregas")
    @ResponseStatus(HttpStatus.CREATED)
    public Lote registrar(@RequestBody JsonNode cuerpo, @RequestHeader("X-Rol") String rol) {
        SolicitudLote lote = leer(cuerpo);
        return servicio.registrar(lote.actorId(), lote.entregas(), rol);
    }

    /**
     * Jackson ignora callado los campos que no conoce: así una `cedula` mandada por error se
     * perdería sin aviso y quien integra creería que está bien. Aquí cualquier campo de más rechaza
     * el lote entero. Los mensajes nombran el campo, nunca su valor.
     */
    private SolicitudLote leer(JsonNode cuerpo) {
        if (cuerpo == null || !cuerpo.isObject() || !cuerpo.path("entregas").isArray()) {
            throw new IllegalArgumentException("el lote va como {actorId, entregas: [...]}");
        }
        exigirCampos(cuerpo, CAMPOS_LOTE, "el lote");
        for (JsonNode entrega : cuerpo.get("entregas")) {
            if (entrega.isObject()) {
                exigirCampos(entrega, CAMPOS_ENTREGA, "cada entrega");
            }
        }
        try {
            return json.treeToValue(cuerpo, SolicitudLote.class);
        } catch (JacksonException e) {
            throw new IllegalArgumentException("faltan datos o tienen un formato inválido (la fecha va como AAAA-MM-DD)");
        }
    }

    private static void exigirCampos(JsonNode nodo, Set<String> permitidos, String que) {
        for (String campo : nodo.propertyNames()) {
            if (!permitidos.contains(campo)) {
                throw new IllegalArgumentException("%s no lleva el campo «%s»; solo %s. La cédula nunca se envía: va el seudónimo en beneficiario"
                        .formatted(que, campo.length() > 40 ? campo.substring(0, 40) : campo, permitidos.stream().sorted().toList()));
            }
        }
    }

    @GetMapping("/entregas")
    public List<Registro> entregas(@RequestParam(required = false) Integer limit) {
        return servicio.entregas(limit);
    }

    @GetMapping("/lotes")
    public List<Lote> lotes() {
        return servicio.lotes();
    }

    @GetMapping("/zonas")
    public List<Zona> zonas() {
        return servicio.zonas();
    }

    @PostMapping("/zonas")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> crearZona(@RequestBody Zona zona, @RequestHeader("X-Rol") String rol) {
        return Map.of("id", servicio.crearZona(zona, rol));
    }

    @GetMapping("/cobertura")
    public List<Cobertura.Publica> cobertura(@RequestParam(required = false) String tipo,
                                             @RequestParam(required = false) Integer ventana) {
        // k-anonimato: una vereda con 1 a 4 entregas podría señalar a un hogar.
        return servicio.cobertura(tipo, ventana).stream().map(Cobertura::publica).toList();
    }

    @GetMapping("/alertas")
    public List<Alerta> alertas() {
        return servicio.alertas();
    }

    /** Carga los datos SINTÉTICOS de la demo (una sola vez). Con MODO_DATOS=real responde 409 `solo_en_demo`. */
    @PostMapping("/demo")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> cargarDemo(@RequestHeader("X-Rol") String rol) {
        modo.soloEnDemo("la carga de entregas sintéticas");
        return demo.cargar(rol);
    }
}
