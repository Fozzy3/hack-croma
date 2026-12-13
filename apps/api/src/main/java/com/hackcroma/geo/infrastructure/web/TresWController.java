package com.hackcroma.geo.infrastructure.web;

import com.hackcroma.geo.GeoModule;
import com.hackcroma.geo.application.TresWService;
import com.hackcroma.geo.domain.TresW;
import com.hackcroma.shared.KAnonimato;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

/**
 * El 3W/4W del geovisor: quién hace qué, dónde y cuándo (docs/tres-w.md).
 *
 *   GET /geo/3w?desde=2026-08-10&hasta=2026-12-31&rubro=Agua
 *
 * Las entregas cuentan hogares: con k-anonimato ({@link KAnonimato}), de 1 a 4 por actor y municipio salen como
 * «<5», y el total del municipio también si es tan pequeño. Las asignaciones son contratos con empresas y van
 * completas.
 */
@RestController
@RequestMapping("/geo")
@GeoModule
public class TresWController {

    private final TresWService tresW;
    private final ObjectMapper json;

    public TresWController(TresWService tresW, ObjectMapper json) {
        this.tresW = tresW;
        this.json = json;
    }

    /** El mismo esquema de {@link TresW}, con `entregas` y la `cantidad` de las entregas como número o «<5». */
    @GetMapping("/3w")
    public Map<String, Object> tresW(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                       @RequestParam(required = false) String rubro) {
        return publico(json.convertValue(tresW.armar(desde, hasta, rubro), LinkedHashMap.class));
    }

    /** Por municipio: el total de entregas es una celda y las entregas de cada actor, un grupo con ese total. */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> publico(Map<String, Object> tresW) {
        for (Map<String, Object> m : (List<Map<String, Object>>) tresW.getOrDefault("municipios", List.of())) {
            KAnonimato.suprimir(m, "entregas");
            List<Map<String, Object>> entregas = new ArrayList<>();
            for (Map<String, Object> a : (List<Map<String, Object>>) m.getOrDefault("actividades", List.of())) {
                if ("entrega".equals(a.get("fuente"))) {
                    entregas.add(a);
                }
            }
            List<Object> celdas = KAnonimato.grupo(entregas.stream().map(a -> ((Number) a.get("cantidad")).longValue()).toList());
            for (int i = 0; i < entregas.size(); i++) {
                entregas.get(i).put("cantidad", celdas.get(i));
            }
        }
        return tresW;
    }
}
