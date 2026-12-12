package com.hackcroma.analisis.infrastructure.persistence;

import com.hackcroma.analisis.AnalisisModule;
import com.hackcroma.analisis.application.AnalisisService;
import com.hackcroma.facturas.domain.CobrosSecop;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Plan de pagos de SECOP II. Un CUFE de prueba responde sin warehouse, para la demo, y dice que es simulado. */
@Component
@AnalisisModule
public class CobrosWarehouse implements CobrosSecop {

    /** El de docs/demo/factura-cobrada-en-secop.xml. */
    public static final String CUFE_DE_PRUEBA = "c0b7ada5".repeat(12);

    private final AnalisisDb db;
    private final AnalisisService analisis;

    public CobrosWarehouse(AnalisisDb db, AnalisisService analisis) {
        this.db = db;
        this.analisis = analisis;
    }

    @Override
    public boolean disponible(String cufe) {
        return cufe.equals(CUFE_DE_PRUEBA) || db.configurada();
    }

    @Override
    @SuppressWarnings("unchecked")
    public Optional<String> buscar(String cufe) {
        if (cufe.equals(CUFE_DE_PRUEBA)) {
            return Optional.of("el contrato ficticio CO1.PCCNTR.0000001 de la Gobernación Ejemplo (registro simulado)");
        }
        List<Map<String, Object>> pagos = (List<Map<String, Object>>) analisis.cufe(cufe).get("pagos");
        return pagos.stream().findFirst().map(p -> "el contrato %s de %s%s".formatted(p.get("id_contrato"), p.get("entidad"),
                pagos.size() > 1 ? " y en otros " + (pagos.size() - 1) + " pagos" : ""));
    }
}
