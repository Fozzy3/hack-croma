package com.hackcroma.ocds;

import static org.assertj.core.api.Assertions.assertThat;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.cupo.domain.Asignacion;
import com.hackcroma.ocds.application.OcdsService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@SuppressWarnings("unchecked")
class OcdsTest extends BaseDePrueba {

    @Autowired
    OcdsService ocds;

    @Test
    void unContratoAceptadoSaleComoEntregaOcdsConSusPartes() {
        Asignacion a = asignar(proveedor, 10, M);

        Map<String, Object> paquete = ocds.paquete("https://api.ejemplo/ocds");

        assertThat(paquete).containsEntry("version", "1.1").containsKey("publisher");
        List<Map<String, Object>> entregas = (List<Map<String, Object>>) paquete.get("releases");
        assertThat(entregas).hasSize(1);
        Map<String, Object> e = entregas.get(0);
        assertThat(e.get("ocid")).isEqualTo(OcdsService.PREFIJO + "-" + a.id());
        assertThat((List<String>) e.get("tag")).containsExactly("award", "contract");
        List<Map<String, Object>> partes = (List<Map<String, Object>>) e.get("parties");
        assertThat(partes).extracting(p -> p.get("id")).containsExactly("actor-" + estado, "CO-NIT-999000001");
        Map<String, Object> contrato = ((List<Map<String, Object>>) e.get("contracts")).get(0);
        assertThat((Map<String, Object>) contrato.get("value")).containsEntry("amount", 10 * M).containsEntry("currency", "COP");
    }

    @Test
    void unaFacturaPagadaSaleComoTransaccionDelContrato() {
        Asignacion a = asignar(proveedor, 10, M);
        jdbc.update("""
                INSERT INTO factura (asignacion_id, numero, cufe, fecha, cantidad, precio_unitario, total, estado)
                VALUES (?, 'EJ-1', repeat('a', 96), DATE '2026-12-12', 10, ?, ?, 'pagada')""", a.id(), M, 10 * M);

        Map<String, Object> e = ((List<Map<String, Object>>) ocds.paquete("u").get("releases")).get(0);

        assertThat((List<String>) e.get("tag")).contains("implementation");
        Map<String, Object> contrato = ((List<Map<String, Object>>) e.get("contracts")).get(0);
        List<Map<String, Object>> tx = (List<Map<String, Object>>) ((Map<String, Object>) contrato.get("implementation")).get("transactions");
        assertThat(tx).singleElement().satisfies(t -> {
            assertThat((Map<String, Object>) t.get("value")).containsEntry("amount", 10 * M);
            assertThat((Map<String, Object>) t.get("payee")).containsEntry("id", "CO-NIT-999000001");
        });
    }

    @Test
    void losIntentosBloqueadosNoSonContratos() {
        asignar(proveedor, 2_000, M); // $2.000 M: no cabe en el tope de Agua

        assertThat((List<?>) ocds.paquete("u").get("releases")).isEmpty();
    }
}
