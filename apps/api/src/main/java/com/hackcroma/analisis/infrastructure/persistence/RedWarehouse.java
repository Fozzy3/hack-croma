package com.hackcroma.analisis.infrastructure.persistence;

import com.hackcroma.analisis.AnalisisModule;
import com.hackcroma.colusion.domain.RegistroWarehouse;
import com.hackcroma.proveedores.domain.FichaRegistro;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * La red de proveedores desde el warehouse: core.dim_proveedor (nombre, CIIU del RUES, dirección de SECOP, matrícula) y
 * los segmentos UNSPSC de sus últimos 50 contratos en core.fact_contrato. Las ficticias (999…) no se buscan aquí.
 */
@Component
@AnalisisModule
public class RedWarehouse implements RegistroWarehouse {

    private static final Pattern CIIU = Pattern.compile("(?<!\\d)(\\d{4})(?!\\d)");

    private final AnalisisDb db;

    public RedWarehouse(AnalisisDb db) {
        this.db = db;
    }

    @Override
    public Optional<FichaRegistro> ficha(String nit) {
        if (nit.startsWith("999") || !db.configurada()) {
            return Optional.empty();
        }
        return db.one("""
                SELECT p.nombre, p.ciiu, p.direccion, p.fecha_matricula,
                       ARRAY(SELECT DISTINCT left(c.unspsc, 2) FROM (
                               SELECT unspsc FROM core.fact_contrato
                               WHERE doc_proveedor = :nit AND unspsc IS NOT NULL
                               ORDER BY fecha_firma DESC NULLS LAST LIMIT 50) c) AS segmentos
                FROM core.dim_proveedor p WHERE p.documento = :nit""", Map.of("nit", nit)).map(f -> {
                    Set<String> segmentos = new HashSet<>();
                    if (f.get("segmentos") instanceof List<?> lista) {
                        lista.forEach(s -> segmentos.add(String.valueOf(s)));
                    }
                    Object matricula = f.get("fecha_matricula");
                    return new FichaRegistro(nit, (String) f.get("nombre"),
                            matricula == null ? null : LocalDate.parse(matricula.toString().substring(0, 10)),
                            ciiu((String) f.get("ciiu")), (String) f.get("direccion"), null, null, null, segmentos,
                            "Datos abiertos (SECOP, RUES)");
                });
    }

    @Override
    public Set<String> mismaDireccion(String nit) {
        if (nit.startsWith("999") || !db.configurada()) {
            return Set.of();
        }
        Set<String> nits = new HashSet<>();
        db.list("SELECT nits FROM mart.v_direccion_repetida WHERE :nit = ANY (nits)", Map.of("nit", nit)).forEach(f -> {
            if (f.get("nits") instanceof List<?> lista) {
                lista.forEach(n -> nits.add(String.valueOf(n)));
            }
        });
        nits.remove(nit);
        return nits;
    }

    /** El RUES lo trae como "4290", "F4290" o "4290 - Construcción…": quedan los cuatro dígitos. */
    static String ciiu(String texto) {
        if (texto == null) {
            return null;
        }
        Matcher m = CIIU.matcher(texto);
        return m.find() ? m.group(1) : null;
    }
}
