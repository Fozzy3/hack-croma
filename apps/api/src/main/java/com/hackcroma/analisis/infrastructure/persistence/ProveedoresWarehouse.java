package com.hackcroma.analisis.infrastructure.persistence;

import com.hackcroma.analisis.AnalisisModule;
import com.hackcroma.proveedores.domain.HistorialSecop;
import com.hackcroma.proveedores.domain.Verificacion;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Contratos y multas en SECOP, y matrícula en el RUES si el warehouse la tiene (core.dim_proveedor.fecha_matricula). Es la
 * primera fuente; lo que falte lo completa Croma en RegistroOficial. Las empresas ficticias de la demo (NIT 999…) no se
 * buscan aquí: responden desde el registro simulado.
 */
@Component
@AnalisisModule
public class ProveedoresWarehouse implements HistorialSecop {

    private final AnalisisDb db;

    public ProveedoresWarehouse(AnalisisDb db) {
        this.db = db;
    }

    /** Una empresa que no aparece sí da respuesta: cero contratos con el Estado. */
    @Override
    public Optional<Verificacion> consultar(String nit) {
        if (nit.startsWith("999") || !db.configurada()) {
            return Optional.empty();
        }
        // Las vecinas por dirección vienen ya contadas en mart.mv_direccion_proveedor (datos/sql/22_direccion.sql), con índice
        // por documento: antes se recorría core.dim_proveedor con una regexp en cada consulta (unos 20 s por empresa).
        // Más de 20 empresas en una dirección es un edificio de oficinas: no dice nada (igual que mart.v_direccion_repetida).
        return db.one("""
                SELECT COALESCE(p.n_contratos, 0) AS contratos, p.fecha_matricula, COALESCE(p.n_multas, 0) AS multas,
                       COALESCE((SELECT d.vecinas FROM mart.mv_direccion_proveedor d WHERE d.documento = p.documento), 0)
                           AS misma_direccion,
                       (SELECT min(fecha_corte) FROM core.corte WHERE tabla = 'dim_proveedor') AS corte
                FROM (SELECT CAST(:nit AS text) AS nit) q LEFT JOIN core.dim_proveedor p ON p.documento = q.nit
                LIMIT 1""", Map.of("nit", nit)).map(f -> {
                    int vecinas = entero(f.get("misma_direccion"));
                    LocalDate matricula = fecha(f.get("fecha_matricula"));
                    return new Verificacion(matricula == null ? "SECOP" : "SECOP y RUES", entero(f.get("contratos")), matricula,
                            entero(f.get("multas")), vecinas < 20 ? vecinas : 0, fecha(f.get("corte")));
                });
    }

    private static int entero(Object n) {
        return ((Number) n).intValue();
    }

    private static LocalDate fecha(Object iso) {
        return iso == null ? null : LocalDate.parse(iso.toString());
    }
}
