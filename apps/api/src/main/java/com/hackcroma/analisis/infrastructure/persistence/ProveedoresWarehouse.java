package com.hackcroma.analisis.infrastructure.persistence;

import com.hackcroma.analisis.AnalisisModule;
import com.hackcroma.proveedores.domain.RegistroProveedores;
import com.hackcroma.proveedores.domain.Verificacion;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Contratos y multas en SECOP, y matrícula en el RUES si el warehouse la tiene. Las empresas ficticias de la demo (NIT 999…) no están
 * en ninguna fuente: las responde una lista fija y la pantalla dice que es simulada.
 */
@Component
@AnalisisModule
public class ProveedoresWarehouse implements RegistroProveedores {

    private static final Map<String, Verificacion> FICTICIAS = Map.of(
            "999000001", simulada(14, "2012-03-01"),
            "999000002", simulada(5, "2017-06-15"),
            "999000003", simulada(21, "2009-09-09"),
            "999000004", simulada(9, "2015-01-20"),
            "999000005", simulada(0, "2026-09-20"),
            "999000006", simulada(0, "2026-10-05"));

    private final AnalisisDb db;

    public ProveedoresWarehouse(AnalisisDb db) {
        this.db = db;
    }

    /** Una empresa que no aparece sí da respuesta: cero contratos con el Estado. */
    @Override
    public Optional<Verificacion> consultar(String nit) {
        if (nit.startsWith("999")) {
            return Optional.ofNullable(FICTICIAS.get(nit));
        }
        if (!db.configurada()) {
            return Optional.empty();
        }
        // Más de 20 empresas en una dirección es un edificio de oficinas: no dice nada (igual que mart.v_direccion_repetida).
        return db.one("""
                SELECT COALESCE(p.n_contratos, 0) AS contratos, p.fecha_matricula, COALESCE(p.n_multas, 0) AS multas,
                       (SELECT count(*) FROM core.dim_proveedor o
                        WHERE o.documento <> p.documento AND length(regexp_replace(p.direccion, '[^A-Za-z0-9]', '', 'g')) >= 8
                          AND upper(regexp_replace(o.direccion, '[^A-Za-z0-9]', '', 'g'))
                            = upper(regexp_replace(p.direccion, '[^A-Za-z0-9]', '', 'g'))) AS misma_direccion,
                       (SELECT min(fecha_corte) FROM core.corte WHERE tabla = 'dim_proveedor') AS corte
                FROM (SELECT CAST(:nit AS text) AS nit) q LEFT JOIN core.dim_proveedor p ON p.documento = q.nit
                LIMIT 1""", Map.of("nit", nit)).map(f -> {
                    int vecinas = entero(f.get("misma_direccion"));
                    LocalDate matricula = fecha(f.get("fecha_matricula"));
                    return new Verificacion(matricula == null ? "SECOP" : "SECOP y RUES", entero(f.get("contratos")), matricula,
                            entero(f.get("multas")), vecinas < 20 ? vecinas : 0, fecha(f.get("corte")));
                });
    }

    private static Verificacion simulada(int contratos, String matricula) {
        return new Verificacion("simulado", contratos, LocalDate.parse(matricula), 0, 0, null);
    }

    private static int entero(Object n) {
        return ((Number) n).intValue();
    }

    private static LocalDate fecha(Object iso) {
        return iso == null ? null : LocalDate.parse(iso.toString());
    }
}
