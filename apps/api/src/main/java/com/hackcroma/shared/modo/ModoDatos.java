package com.hackcroma.shared.modo;

import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Qué datos sirve esta instancia de la API. En producción hay dos: `api` (quien entra con Google) en modo `real`, con
 * la base cargada desde la bodega de datos abiertos (SECOP y RUES), y `api-demo` («Probar la demo») en modo `demo`, con
 * datos ficticios. En modo real se rechaza todo lo que inyecta datos inventados ({@link SoloEnDemo}, 409
 * `solo_en_demo`). Por defecto `demo`, para que el desarrollo local y las pruebas sigan igual.
 */
@Component
public class ModoDatos {

    public static final String REAL = "real";
    public static final String DEMO = "demo";

    private final String modo;

    public ModoDatos(@Value("${kupo.modo-datos:demo}") String modo) {
        String limpio = modo == null || modo.isBlank() ? DEMO : modo.strip().toLowerCase(Locale.ROOT);
        if (!limpio.equals(REAL) && !limpio.equals(DEMO)) {
            throw new IllegalArgumentException("MODO_DATOS debe ser real o demo, no «%s»".formatted(modo));
        }
        this.modo = limpio;
    }

    public String modo() {
        return modo;
    }

    public boolean real() {
        return REAL.equals(modo);
    }

    /** `que` es el sujeto de la frase «… solo existe en la demo». */
    public void soloEnDemo(String que) {
        if (real()) {
            throw new SoloEnDemo(que);
        }
    }

    /** Las empresas con NIT 999… solo existen en el registro simulado de la demo. */
    public void sinEmpresasFicticias(String nit) {
        if (real() && nit != null && nit.strip().startsWith("999")) {
            throw new SoloEnDemo("la empresa ficticia con NIT " + nit.strip());
        }
    }

    /** 409 `solo_en_demo`: la operación inventaría datos y esta instancia sirve datos reales. */
    public static class SoloEnDemo extends RuntimeException {
        public SoloEnDemo(String que) {
            super("Aquí se trabaja con datos reales y no se cargan datos inventados: %s solo existe en la demo («Probar la demo»)"
                    .formatted(que));
        }
    }
}
