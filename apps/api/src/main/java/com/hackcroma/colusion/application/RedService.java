package com.hackcroma.colusion.application;

import com.hackcroma.colusion.domain.Colusion;
import com.hackcroma.colusion.domain.Cotizacion;
import com.hackcroma.colusion.domain.Red;
import com.hackcroma.colusion.domain.RegistroWarehouse;
import com.hackcroma.proveedores.domain.FichaRegistro;
import com.hackcroma.proveedores.domain.Nit;
import com.hackcroma.proveedores.domain.RuesProcuraduria;
import com.hackcroma.proveedores.infrastructure.registro.RegistroSimulado;
import com.hackcroma.shared.croma.CromaMapper;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/**
 * Junta las fuentes de la red de proveedores, en este orden: RUES por Croma (solo con `CROMA_API_KEY`), el warehouse de
 * datos abiertos y lo declarado al inscribirse en esta plataforma. Las ficticias de la demo (NIT 999…) responden solo
 * desde el registro simulado y nunca se mezclan con las reales. Quién cotizó con quién sale de las comparaciones
 * guardadas (`comparacion_colusion`). Cada fuente que falla se omite.
 *
 * <p>Las huellas de personas se calculan al leer y no se guardan en ninguna tabla nueva: la caché de Croma ya existía.
 */
@Service
public class RedService {

    private static final Logger LOG = LoggerFactory.getLogger(RedService.class);
    /** Respuestas del RUES en caché que se revisan para buscar huellas compartidas. */
    private static final int MAXIMO_CACHE = 2_000;

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final ObjectProvider<RuesProcuraduria> croma;
    private final ObjectProvider<RegistroWarehouse> warehouse;

    public RedService(JdbcTemplate jdbc, ObjectMapper json, ObjectProvider<RuesProcuraduria> croma,
                      ObjectProvider<RegistroWarehouse> warehouse) {
        this.jdbc = jdbc;
        this.json = json;
        this.croma = croma;
        this.warehouse = warehouse;
    }

    /** `unspsc` opcional: segmento (o código) de lo que se compra ahora, para comparar con la actividad de la empresa. */
    public Red red(String nitCrudo, String unspsc) {
        String nit = Nit.normalizar(nitCrudo);
        if (unspsc != null && !unspsc.isBlank() && !unspsc.strip().matches("\\d{2,8}")) {
            throw new IllegalArgumentException("el código UNSPSC va en dígitos: el segmento (2) o el código completo (8)");
        }
        return Red.armar(nit, new Fuentes(), unspsc == null || unspsc.isBlank() ? null : unspsc.strip().substring(0, 2));
    }

    /**
     * Para comparar cotizaciones: lo que comparten dos de las empresas según sus registros. Consulta las fichas una vez
     * (Croma en vivo para cinco como máximo). Un NIT inválido no se busca: la comparación ya lo rechaza.
     */
    public Colusion.Vinculos vinculos(List<Cotizacion> cotizaciones) {
        Fuentes fuentes = new Fuentes();
        Map<String, FichaRegistro> fichas = new HashMap<>();
        int enVivo = 0;
        for (Cotizacion c : cotizaciones) {
            try {
                String nit = Nit.normalizar(c == null ? null : c.nit());
                if (!fichas.containsKey(nit)) {
                    fuentes.ficha(nit, enVivo++ < 5).ifPresent(f -> fichas.put(nit, f));
                }
            } catch (IllegalArgumentException e) {
                // la validación de la comparación dirá qué está mal
            }
        }
        return (a, b) -> Red.vinculos(fichas.get(a), fichas.get(b));
    }

    /** Las fuentes de una consulta. Guarda lo leído mientras dura: la caché del RUES se recorre una sola vez. */
    private final class Fuentes implements Red.Fuente {

        private List<FichaRegistro> ruesGuardado;

        @Override
        public Optional<FichaRegistro> ficha(String nit, boolean enVivo) {
            if (RegistroSimulado.ficticia(nit)) {
                return RegistroSimulado.ficha(nit);
            }
            List<FichaRegistro> encontradas = new ArrayList<>();
            RuesProcuraduria vivo = enVivo ? croma.getIfAvailable() : null;
            FichaRegistro rues = vivo != null ? intentar("RUES", () -> vivo.ficha(nit).orElse(null)) : ruesGuardado(nit);
            if (rues != null) {
                encontradas.add(rues);
            }
            RegistroWarehouse w = warehouse.getIfAvailable();
            if (w != null) {
                FichaRegistro f = intentar("warehouse", () -> w.ficha(nit).orElse(null));
                if (f != null) {
                    encontradas.add(f);
                }
            }
            inscrita(nit).ifPresent(encontradas::add);
            return encontradas.stream().reduce(FichaRegistro::completar);
        }

        @Override
        public Set<String> candidatos(FichaRegistro ficha) {
            Set<String> nits = new TreeSet<>();
            if (RegistroSimulado.ficticia(ficha.nit())) {
                RegistroSimulado.fichas().stream().filter(o -> !Red.vinculos(ficha, o).isEmpty()).forEach(o -> nits.add(o.nit()));
                return nits;
            }
            RegistroWarehouse w = warehouse.getIfAvailable();
            if (w != null) {
                Set<String> vecinas = intentar("warehouse", () -> w.mismaDireccion(ficha.nit()));
                if (vecinas != null) {
                    nits.addAll(vecinas);
                }
            }
            for (FichaRegistro o : inscritas()) {
                if (!Red.vinculos(ficha, o).isEmpty()) {
                    nits.add(o.nit());
                }
            }
            for (FichaRegistro o : ruesGuardado()) {
                if (!Red.vinculos(ficha, o).isEmpty()) {
                    nits.add(o.nit());
                }
            }
            nits.remove(ficha.nit());
            nits.removeIf(RegistroSimulado::ficticia);
            return nits;
        }

        @Override
        public Map<String, Red.Cooferente> cooferentes(String nit) {
            Map<String, Red.Cooferente> salida = new LinkedHashMap<>();
            try {
                jdbc.query("""
                        SELECT e->>'nit' AS nit, max(e->>'razonSocial') AS razon, count(DISTINCT c.id) AS veces
                        FROM comparacion_colusion c CROSS JOIN LATERAL jsonb_array_elements(c.proveedores) e
                        WHERE c.proveedores @> jsonb_build_array(jsonb_build_object('nit', ?::text)) AND e->>'nit' <> ?
                        GROUP BY 1 ORDER BY veces DESC, 1 LIMIT 15""", rs -> {
                    String otro = normalizar(rs.getString("nit"));
                    if (otro != null && !otro.equals(nit) && RegistroSimulado.ficticia(otro) == RegistroSimulado.ficticia(nit)) {
                        salida.merge(otro, new Red.Cooferente(rs.getString("razon"), rs.getInt("veces")),
                                (x, y) -> new Red.Cooferente(x.razonSocial(), x.veces() + y.veces()));
                    }
                }, nit, nit);
            } catch (RuntimeException e) {
                LOG.warn("No se leyeron las comparaciones guardadas: {}", e.getMessage());
            }
            return salida;
        }

        /** Lo que declaró al inscribirse aquí. La fecha es la de creación declarada, no la matrícula verificada. */
        private Optional<FichaRegistro> inscrita(String nit) {
            return inscritas().stream().filter(f -> f.nit().equals(nit)).findFirst();
        }

        private List<FichaRegistro> inscritas;

        private List<FichaRegistro> inscritas() {
            if (inscritas == null) {
                inscritas = jdbc.query("SELECT nit, razon_social, fecha_creacion, ciiu, direccion FROM proveedor WHERE nit NOT LIKE '999%'",
                        (rs, i) -> new FichaRegistro(rs.getString("nit"), rs.getString("razon_social"),
                                rs.getObject("fecha_creacion", LocalDate.class), rs.getString("ciiu"), rs.getString("direccion"),
                                null, null, null, null, "Inscripción (declarado)"));
            }
            return inscritas;
        }

        private FichaRegistro ruesGuardado(String nit) {
            return ruesGuardado().stream().filter(f -> f.nit().equals(nit)).findFirst().orElse(null);
        }

        /** Respuestas del RUES que ya están en la caché de Croma (de cualquier fecha): no cuestan créditos. */
        private List<FichaRegistro> ruesGuardado() {
            if (ruesGuardado == null) {
                ruesGuardado = new ArrayList<>();
                try {
                    jdbc.query("""
                            SELECT nit, respuesta::text AS respuesta FROM croma_consulta WHERE fuente = 'rues'
                            ORDER BY consultada_en DESC LIMIT ?""", rs -> {
                        CromaMapper.Rues r = CromaMapper.rues(json.readTree(rs.getString("respuesta")));
                        if (r.encontrada()) {
                            ruesGuardado.add(new FichaRegistro(rs.getString("nit"), r.razonSocial(), r.matricula(), r.ciiu(),
                                    r.direccion(), r.representantes(), r.socios(), r.telefonos(), null, "RUES (Croma, caché)"));
                        }
                    }, MAXIMO_CACHE);
                } catch (RuntimeException e) {
                    LOG.warn("No se leyó la caché del RUES: {}", e.getMessage());
                }
            }
            return ruesGuardado;
        }
    }

    private static String normalizar(String nit) {
        try {
            return Nit.normalizar(nit);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static <T> T intentar(String fuente, Supplier<T> consulta) {
        try {
            return consulta.get();
        } catch (RuntimeException e) {
            LOG.warn("{} no respondió para la red de proveedores: {}", fuente, e.getMessage());
            return null;
        }
    }
}
