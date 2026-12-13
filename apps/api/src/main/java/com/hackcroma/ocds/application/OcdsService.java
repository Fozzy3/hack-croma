package com.hackcroma.ocds.application;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Los contratos aceptados en el Open Contracting Data Standard (OCDS 1.1): un paquete de entregas
 * (release package) con una entrega por contrato, su adjudicación, sus partes y los pagos hechos.
 *
 * Solo lectura y solo lo que ya es público en un proceso de contratación: entidad, proveedor (siempre
 * una empresa: el NIT empieza por 8 o 9), objeto, valores y pagos. No salen beneficiarios, quién
 * recibió, llamadas ni alertas. Los intentos bloqueados tampoco: no son contratos.
 */
@Service
public class OcdsService {

    /** Prefijo de prueba: en producción lo asigna Open Contracting Partnership al publicador. */
    public static final String PREFIJO = "ocds-kupo00";
    private static final String MONEDA = "COP";

    private final JdbcTemplate jdbc;

    public OcdsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> paquete(String uri) {
        String emergencia = jdbc.queryForObject("SELECT nombre FROM emergencia WHERE id = 1", String.class);
        Map<Long, List<Map<String, Object>>> pagos = pagos();
        List<Map<String, Object>> entregas = jdbc.query("""
                SELECT a.id, a.creada_en, a.item, a.unidad, a.cantidad, a.precio_unitario, a.valor, a.municipio, a.acto,
                       ac.id AS actor_id, ac.nombre AS actor, ac.tipo AS actor_tipo,
                       r.id AS rubro_id, r.nombre AS rubro,
                       p.id AS proveedor_id, p.nit, p.razon_social
                FROM asignacion a
                JOIN actor ac ON ac.id = a.actor_id
                JOIN rubro r ON r.id = a.rubro_id
                LEFT JOIN proveedor p ON p.id = a.proveedor_id
                WHERE a.estado = 'aceptada'
                ORDER BY a.id""", (rs, n) -> {
            long id = rs.getLong("id");
            String fecha = fecha(rs.getObject("creada_en", OffsetDateTime.class));
            Map<String, Object> comprador = parte("actor-" + rs.getLong("actor_id"), rs.getString("actor"));
            Map<String, Object> proveedor = rs.getObject("proveedor_id") == null
                    ? parte("proveedor-sin-registro-" + id, "Proveedor sin registro en KUPO")
                    : parte("CO-NIT-" + rs.getString("nit"), rs.getString("razon_social"));
            Map<String, Object> valor = valor(rs.getLong("valor"));

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", "1");
            item.put("description", rs.getString("item") + " · " + rs.getString("municipio"));
            item.put("classification", Map.of("scheme", "KUPO-RUBRO", "id", String.valueOf(rs.getLong("rubro_id")),
                    "description", rs.getString("rubro")));
            item.put("quantity", rs.getLong("cantidad"));
            item.put("unit", Map.of("name", rs.getString("unidad"), "value", valor(rs.getLong("precio_unitario"))));

            Map<String, Object> partComprador = new LinkedHashMap<>(comprador);
            partComprador.put("roles", List.of("buyer", "payer"));
            partComprador.put("details", Map.of("tipo", rs.getString("actor_tipo")));
            Map<String, Object> partProveedor = new LinkedHashMap<>(proveedor);
            partProveedor.put("roles", List.of("supplier", "payee"));
            if (rs.getObject("proveedor_id") != null) {
                partProveedor.put("identifier", Map.of("scheme", "CO-RUE", "id", rs.getString("nit"),
                        "legalName", rs.getString("razon_social")));
            }

            Map<String, Object> adjudicacion = new LinkedHashMap<>();
            adjudicacion.put("id", "adjudicacion-" + id);
            adjudicacion.put("status", "active");
            adjudicacion.put("date", fecha);
            adjudicacion.put("value", valor);
            adjudicacion.put("suppliers", List.of(proveedor));
            adjudicacion.put("items", List.of(item));

            List<Map<String, Object>> transacciones = new ArrayList<>();
            for (Map<String, Object> pago : pagos.getOrDefault(id, List.of())) {
                Map<String, Object> t = new LinkedHashMap<>(pago);
                t.put("payer", comprador);
                t.put("payee", proveedor);
                transacciones.add(t);
            }
            Map<String, Object> contrato = new LinkedHashMap<>();
            contrato.put("id", "contrato-" + id);
            contrato.put("awardID", "adjudicacion-" + id);
            contrato.put("title", rs.getString("item"));
            contrato.put("description", "Acto administrativo: " + rs.getString("acto"));
            contrato.put("status", "active");
            contrato.put("value", valor);
            contrato.put("dateSigned", fecha);
            contrato.put("items", List.of(item));
            contrato.put("implementation", Map.of("transactions", transacciones));

            Map<String, Object> entrega = new LinkedHashMap<>();
            String ocid = PREFIJO + "-" + id;
            entrega.put("ocid", ocid);
            entrega.put("id", ocid + "-" + (transacciones.isEmpty() ? "contrato" : "pagos-" + transacciones.size()));
            entrega.put("date", fecha);
            entrega.put("tag", transacciones.isEmpty() ? List.of("award", "contract") : List.of("award", "contract", "implementation"));
            entrega.put("initiationType", "tender");
            entrega.put("language", "es");
            entrega.put("parties", List.of(partComprador, partProveedor));
            entrega.put("buyer", comprador);
            entrega.put("tender", Map.of("id", "proceso-" + id, "title", rs.getString("item"),
                    "procurementMethodDetails", "Contratación de urgencia manifiesta"));
            entrega.put("awards", List.of(adjudicacion));
            entrega.put("contracts", List.of(contrato));
            return entrega;
        });

        Map<String, Object> paquete = new LinkedHashMap<>();
        paquete.put("uri", uri);
        paquete.put("version", "1.1");
        paquete.put("publishedDate", Instant.now().toString());
        paquete.put("publisher", Map.of("name", "KUPO · " + emergencia));
        paquete.put("license", "https://creativecommons.org/licenses/by/4.0/");
        paquete.put("publicationPolicy", "https://kupo.lumak.co/privacidad");
        paquete.put("releases", entregas);
        return paquete;
    }

    /** Las facturas pagadas, como transacciones de cada contrato. Fecha: la de la factura. */
    private Map<Long, List<Map<String, Object>>> pagos() {
        Map<Long, List<Map<String, Object>>> porContrato = new LinkedHashMap<>();
        jdbc.query("""
                SELECT f.id, f.asignacion_id, f.numero, f.fecha, f.total
                FROM factura f WHERE f.estado = 'pagada' ORDER BY f.id""", rs -> {
            Map<String, Object> t = new LinkedHashMap<>();
            t.put("id", "factura-" + rs.getLong("id"));
            t.put("source", "Factura electrónica " + rs.getString("numero"));
            t.put("date", rs.getDate("fecha").toLocalDate().atStartOfDay().atOffset(ZoneOffset.ofHours(-5)).toString());
            t.put("value", valor(rs.getLong("total")));
            porContrato.computeIfAbsent(rs.getLong("asignacion_id"), k -> new ArrayList<>()).add(t);
        });
        return porContrato;
    }

    private static Map<String, Object> parte(String id, String nombre) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("id", id);
        p.put("name", nombre);
        return p;
    }

    private static Map<String, Object> valor(long pesos) {
        return Map.of("amount", pesos, "currency", MONEDA);
    }

    private static String fecha(OffsetDateTime t) {
        return t == null ? null : t.toInstant().toString();
    }
}
