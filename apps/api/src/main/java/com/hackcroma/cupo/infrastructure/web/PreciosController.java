package com.hackcroma.cupo.infrastructure.web;

import com.hackcroma.cupo.domain.BandaPrecio;
import com.hackcroma.cupo.domain.Geografia;
import com.hackcroma.cupo.domain.PreciosReferencia;
import com.hackcroma.cupo.domain.PreciosReferencia.Referencia;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Banda de precio ajustada por el municipio: la misma que usa la regla de sobreprecio al asignar y al facturar.
 * Solo lectura.
 */
@RestController
public class PreciosController {

    private final ObjectProvider<PreciosReferencia> precios;

    public PreciosController(ObjectProvider<PreciosReferencia> precios) {
        this.precios = precios;
    }

    /** Solo el factor del municipio, sin precio. 404 si no se ubica uno solo. */
    @GetMapping("/precios/factor")
    public Geografia.Factor factor(@RequestParam String municipio) {
        return Geografia.factor(municipio).orElseThrow(() -> noUbicado(municipio));
    }

    /**
     * `base` es un precio base escrito a mano, para cuando la Tienda Virtual no tiene el ítem (la respuesta lo dice
     * en `fuente`). `precio` es lo que cotiza el proveedor: si viene, dice si pasa la banda.
     */
    @GetMapping("/precios/ajustado")
    public Map<String, Object> ajustado(@RequestParam String item, @RequestParam String unidad, @RequestParam String municipio,
                                        @RequestParam(required = false) Long precio, @RequestParam(required = false) Long base) {
        if (item.isBlank() || unidad.isBlank()) {
            throw new IllegalArgumentException("falta el ítem o la unidad");
        }
        if ((precio != null && precio <= 0) || (base != null && base <= 0)) {
            throw new IllegalArgumentException("el precio y la base van en pesos mayores que cero");
        }
        Geografia.Factor factor = Geografia.factor(municipio).orElseThrow(() -> noUbicado(municipio));
        Referencia referencia = null;
        String aviso = null;
        try {
            PreciosReferencia consulta = precios.getIfAvailable();
            referencia = consulta == null ? null : consulta.mediana(item, unidad).orElse(null);
        } catch (RuntimeException e) {
            aviso = "No se pudo consultar la Tienda Virtual.";
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("item", item);
        out.put("unidad", unidad);
        out.put("factor", factor);
        if (referencia == null && base == null) {
            out.put("fuente", null);
            out.put("aviso", aviso != null ? aviso
                    : "No hay precio de referencia para «%s» por %s; escribí un precio base.".formatted(item, unidad));
            return out;
        }
        BandaPrecio banda = referencia != null
                ? BandaPrecio.de(referencia.mediana(), BandaPrecio.TVEC, factor)
                : BandaPrecio.de(base, "precio base escrito a mano", factor);
        String itemReferencia = referencia != null ? referencia.item() : item;
        out.put("itemReferencia", itemReferencia);
        out.put("fuente", banda.fuente());
        out.put("base", banda.base());
        out.put("ajustada", banda.ajustada());
        out.put("umbral", banda.umbral());
        out.put("umbralPlano", Math.round(banda.base() * 1.3));
        if (precio != null) {
            out.put("precio", precio);
            out.put("desviacionPct", banda.desviacionPct(precio));
            out.put("sobreprecio", banda.excede(precio));
            out.put("sobreprecioPlano", precio * 10 > banda.base() * 13);
            out.put("explicacion", banda.explicar(precio, itemReferencia));
        }
        return out;
    }

    private static ResponseStatusException noUbicado(String municipio) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND,
                "no se ubicó «%s» en DIVIPOLA; escribí «municipio, departamento»".formatted(municipio));
    }
}
