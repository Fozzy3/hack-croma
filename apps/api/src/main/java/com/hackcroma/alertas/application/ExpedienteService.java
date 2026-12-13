package com.hackcroma.alertas.application;

import com.hackcroma.ai.domain.RedactorPii;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.blockchain.domain.Block;
import com.hackcroma.blockchain.domain.ChainHasher;
import com.hackcroma.blockchain.domain.Verification;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * El expediente de una alerta, listo para la Contraloría: hechos, partes, evidencia, línea de tiempo, cadena de
 * custodia y normativa, con el SHA-256 de su propio contenido.
 *
 * <p>Sin datos de personas naturales (docs/legal.md, Ley 1581): de las empresas, NIT y razón social; de los
 * beneficiarios, solo conteos y códigos de familia; quien recibe, los teléfonos, las transcripciones y los textos de
 * los reportes ciudadanos no salen. Lo escrito a mano (justificaciones, actos, detalles) pasa por {@link RedactorPii}
 * y el correo de quien hizo cada movimiento se tapa en los bloques.
 *
 * <p>El hash cubre solo `contenido`, serializado en JSON canónico (claves ordenadas, sin espacios, UTF-8). La hora
 * de exportación va por fuera: dos exportaciones sin movimientos en medio dan el mismo hash.
 */
@Service
public class ExpedienteService {

    public static final String FORMATO = "expediente-contraloria/1";
    public static final List<String> ROLES = List.of("supervisor", "coordinador");

    /** Lo que se cita en los bloques: «factura #12», «asignación #3», «colusión #2»… */
    private static final Pattern MENCION = Pattern.compile(
            "(alerta|factura|asignaci[oó]n|proveedor|colusi[oó]n|llamada|recibido) #(\\d+)(?!\\d)");
    /** Quién hizo el movimiento (correo o usuario de Telegram): dato personal, se tapa. */
    private static final Pattern QUIEN = Pattern.compile("\\| quien [^|]+");
    private static final Pattern NOMBRE_TABLA = Pattern.compile("[a-z_][a-z0-9_]{0,62}");
    private static final Pattern DIGITOS_LARGOS = Pattern.compile("\\d{6,}");

    /** Las alertas con nombre para personas. Las que falten salen con su código. */
    private static final Map<String, String> NOMBRES = Map.ofEntries(
            Map.entry("antecedentes", "Antecedentes"),
            Map.entry("empresa_reciente", "Empresa reciente"),
            Map.entry("sin_contratos", "Sin contratos previos"),
            Map.entry("sin_beneficiarios", "Sin beneficiarios finales"),
            Map.entry("direccion_repetida", "Dirección repetida"),
            Map.entry("sobreprecio", "Posible sobreprecio"),
            Map.entry("sin_referencia", "Sin precio de referencia"),
            Map.entry("precio_sin_verificar", "Precio sin verificar"),
            Map.entry("actividad_distinta", "Actividad distinta al rubro"),
            Map.entry("posible_duplicada", "Posible factura duplicada"),
            Map.entry("fecha_anterior", "Factura anterior a la emergencia"),
            Map.entry("cantidad_imposible", "Cantidad imposible"),
            Map.entry("sin_verificar", "Proveedor sin verificar"),
            Map.entry("contratos_no_coinciden", "Contratos previos que no coinciden"),
            Map.entry("matricula_no_coincide", "Fecha de creación que no coincide"),
            Map.entry("multas_secop", "Multas en SECOP"),
            Map.entry("direccion_en_secop", "Dirección compartida en SECOP"),
            Map.entry("posible_duplicidad_entre_actores", "Otro actor ya compró lo mismo"),
            Map.entry("compra_duplicada_actores", "Compra duplicada entre actores (3W)"),
            Map.entry("colusion_rojo", "Cotizaciones en rojo: posible acuerdo entre empresas"),
            Map.entry("colusion_amarillo", "Cotizaciones con una señal por revisar"),
            Map.entry("cobrada_en_secop", "Factura (CUFE) ya cobrada en SECOP"),
            Map.entry("cobro_sin_verificar", "Cobro en SECOP sin verificar"),
            Map.entry("dian_sin_verificar", "Factura sin verificar en la DIAN"),
            Map.entry("sin_respuesta", "Los beneficiarios no contestaron"),
            Map.entry("beneficiario_no_recibio", "Un beneficiario dice que no recibió lo acordado"),
            Map.entry("entrega_incompleta", "Una familia reporta menos de lo facturado"),
            Map.entry("atributo_distinto", "Una familia describe algo distinto a lo facturado"),
            Map.entry("telefono_compartido", "El mismo teléfono para varias familias"),
            Map.entry("urgencia_sin_justificacion_reforzada", "Fase 3 de la urgencia sin justificación reforzada"),
            Map.entry("reputacion_critica", "Reputación crítica del proveedor"),
            Map.entry("entrega_fantasma", "La comunidad reporta que la entrega no llegó (radar ciudadano)"));

    /** Citas estructuradas. `estado` dice qué tanto la leímos; la Resolución 0075 no la pudimos ver. */
    private static final List<Map<String, Object>> NORMATIVA = List.of(
            cita("Ley 1523 de 2012", "art. 66", "Contratación directa en situación de desastre (calamidad pública)",
                    "Los contratos del sismo se celebran por contratación directa bajo reglas entre particulares; los territoriales quedan sujetos al control fiscal de la urgencia manifiesta.",
                    "vigente", "https://cancilleria.gov.co/normograma/compilacion/docs/ley_1523_2012.htm"),
            cita("Ley 80 de 1993", "arts. 40, 41 y 43", "Estatuto General de Contratación de la Administración Pública",
                    "Tope de adiciones (art. 40), perfeccionamiento y pago (art. 41) y envío inmediato del expediente de la urgencia manifiesta al control fiscal (art. 43).",
                    "vigente", "https://cancilleria.gov.co/normograma/compilacion/docs/ley_0080_1993.htm"),
            cita("Ley 1474 de 2011", "arts. 83 y 84", "Estatuto Anticorrupción: supervisión e interventoría",
                    "Quien supervisa debe informar hechos que puedan constituir actos de corrupción o poner en riesgo el contrato; este expediente es ese soporte.",
                    "vigente", null),
            cita("Decreto-Ley 403 de 2020", null, "Control fiscal: vigilancia y seguimiento permanente, alertas y advertencia",
                    "La Contraloría puede advertir de forma preventiva y sin efecto vinculante; el expediente le da los hechos y la evidencia para hacerlo.",
                    "vigente (alcance según lectura nuestra)", null),
            cita("Ley 1581 de 2012", null, "Protección de datos personales",
                    "Por eso el expediente no trae cédulas, teléfonos ni nombres de personas naturales: beneficiarios solo como conteos o códigos.",
                    "vigente", "https://cancilleria.gov.co/normograma/compilacion/docs/ley_1581_2012.htm"),
            cita("Decreto 1420 de 2026", null, "Contratación directa para atender el sismo",
                    "Avalado con condiciones por la Sentencia C-394 de 2026: la contratación directa vale hasta 12 meses después de la declaratoria.",
                    "vigente", "https://cancilleria.gov.co/normograma/compilacion/docs/decreto_1420_2026.htm"),
            cita("Resolución 0075 de 2026 de la Contraloría General de la República", null,
                    "Plan especial de vigilancia con analítica y alertas tempranas",
                    "Citada como el plan de alertas tempranas al que se entrega este expediente.",
                    "por verificar: solo la vimos citada en prensa, no leímos su texto", null));

    private final JdbcTemplate jdbc;
    private final LedgerService ledger;
    /** Un mapper propio y fijo: el hash no puede depender de cómo se configure el de Spring. */
    private final ObjectMapper canonico = JsonMapper.builder().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).build();

    public ExpedienteService(JdbcTemplate jdbc, LedgerService ledger) {
        this.jdbc = jdbc;
        this.ledger = ledger;
    }

    /** `generadoEn`, `contenido` e `integridad` (con el SHA-256 de `contenido`). */
    public record Expediente(String formato, String generadoEn, Map<String, Object> contenido, Map<String, Object> integridad) {
    }

    public static void exigirRol(String rol) {
        if (rol == null || !ROLES.contains(rol)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "el expediente lo exporta el supervisor o el coordinador");
        }
    }

    /** Una sola foto de la base: la evidencia y la verificación de la cadena son del mismo instante. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Expediente armar(long alertaId) {
        Map<String, Object> alerta = jdbc.queryForList("SELECT * FROM alerta WHERE id = ?", alertaId).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "no existe la alerta " + alertaId));
        Long facturaId = largo(alerta.get("factura_id"));
        Long asignacionId = largo(alerta.get("asignacion_id"));
        Long proveedorId = largo(alerta.get("proveedor_id"));

        Map<String, Object> factura = facturaId == null ? null : jdbc.queryForList("""
                SELECT f.*, v.dian, v.secop, v.radian FROM factura f LEFT JOIN verificacion_factura v ON v.factura_id = f.id
                WHERE f.id = ?""", facturaId).getFirst();
        if (factura != null) {
            asignacionId = largo(factura.get("asignacion_id"));
        }
        Map<String, Object> contrato = asignacionId == null ? null
                : jdbc.queryForList("SELECT * FROM asignacion WHERE id = ?", asignacionId).getFirst();
        if (contrato != null && proveedorId == null) {
            proveedorId = largo(contrato.get("proveedor_id"));
        }
        Map<String, Object> proveedor = proveedorId == null ? null : jdbc.queryForList("""
                SELECT p.id, p.nit, p.razon_social, p.ciiu, p.fecha_creacion, p.inscrito_en, p.contratos_previos,
                       p.monto_maximo, p.estado, v.fuente, v.contratos, v.matricula, v.multas, v.misma_direccion, v.sanciones, v.corte
                FROM proveedor p LEFT JOIN verificacion_proveedor v ON v.proveedor_id = p.id WHERE p.id = ?""", proveedorId).getFirst();
        Map<String, Object> actor = contrato == null ? null
                : jdbc.queryForList("SELECT id, nombre, tipo FROM actor WHERE id = ?", contrato.get("actor_id")).getFirst();

        List<Map<String, Object>> mismoCufe = factura == null ? List.of() : jdbc.queryForList("""
                SELECT id, numero, estado, regla, total, creada_en FROM factura WHERE cufe = ? AND id <> ? ORDER BY id""",
                factura.get("cufe"), facturaId);
        List<Map<String, Object>> recibidos = facturaId == null ? List.of() : jdbc.queryForList(
                "SELECT id, fecha, cantidad, rol FROM recibido WHERE factura_id = ? ORDER BY id", facturaId);
        List<Map<String, Object>> llamadas = facturaId == null ? List.of() : jdbc.queryForList("""
                SELECT id, familia, simulada, respuesta, cantidad_esperada, cantidad_reportada, atributo_tipo, atributo_esperado,
                       atributo_reportado, veredicto, rol, creada_en, respondida_en
                FROM llamada WHERE factura_id = ? ORDER BY id""", facturaId);
        List<Map<String, Object>> comparaciones = asignacionId == null ? List.of() : jdbc.queryForList("""
                SELECT id, nivel, proveedores, senales, huella, rol, creada_en FROM comparacion_colusion
                WHERE asignacion_id = ? ORDER BY id""", asignacionId);
        List<Map<String, Object>> reputacion = proveedorId == null ? List.of() : jdbc.queryForList("""
                SELECT id, origen, tipo, llamada_id, delta, puntaje, detalle, rol, creado_en FROM reputacion_evento
                WHERE proveedor_id = ? ORDER BY id""", proveedorId);
        List<Map<String, Object>> hermanas = jdbc.queryForList("""
                SELECT id, tipo, estado, motivo, creada_en FROM alerta
                WHERE id <> ? AND (factura_id = ? OR asignacion_id = ? OR proveedor_id = ?) ORDER BY id""",
                alertaId, alerta.get("factura_id"), alerta.get("asignacion_id"), alerta.get("proveedor_id"));

        // Los bloques del caso: los que citan la alerta, la factura (y sus intentos con el mismo CUFE), el contrato,
        // las comparaciones, las llamadas y los recibidos. El proveedor, solo si la alerta es sobre él.
        Set<String> citas = new LinkedHashSet<>();
        citas.add("alerta#" + alertaId);
        if (facturaId != null) {
            citas.add("factura#" + facturaId);
            mismoCufe.forEach(f -> citas.add("factura#" + f.get("id")));
        }
        if (asignacionId != null) {
            citas.add("asignacion#" + asignacionId);
        }
        if (alerta.get("proveedor_id") != null) {
            citas.add("proveedor#" + proveedorId);
        }
        comparaciones.forEach(c -> citas.add("colusion#" + c.get("id")));
        llamadas.forEach(l -> citas.add("llamada#" + l.get("id")));
        recibidos.forEach(r -> citas.add("recibido#" + r.get("id")));

        List<Block> cadena = ledger.chain();
        Verification verificacion = ledger.verify();
        List<Block> delCaso = cadena.stream().filter(b -> menciona(b.content(), citas)).toList();

        Map<String, Object> contenido = new LinkedHashMap<>();
        contenido.put("formato", FORMATO);
        contenido.put("alertaId", alertaId);
        contenido.put("hechos", hechos(alerta, factura, contrato, proveedor));
        contenido.put("partes", partes(actor, proveedor, comparaciones, llamadas));
        contenido.put("evidencia", evidencia(alerta, factura, contrato, proveedor, mismoCufe, recibidos, llamadas,
                comparaciones, reputacion, hermanas, delCaso));
        contenido.put("lineaDeTiempo", lineaDeTiempo(alerta, factura, contrato, mismoCufe, recibidos, llamadas,
                comparaciones, reputacion));
        contenido.put("cadenaDeCustodia", custodia(delCaso, verificacion));
        contenido.put("normativa", NORMATIVA);

        Map<String, Object> integridad = new LinkedHashMap<>();
        integridad.put("algoritmo", "SHA-256");
        integridad.put("sha256", sha256(canonico(contenido)));
        integridad.put("canonicalizacion", "JSON del objeto `contenido` con las claves ordenadas, sin espacios y en UTF-8 "
                + "(Python: json.dumps(contenido, sort_keys=True, separators=(',', ':'), ensure_ascii=False)).");
        integridad.put("noIncluye", "generadoEn: la hora de exportación no entra en el hash.");
        return new Expediente(FORMATO, Instant.now().toString(), contenido, integridad);
    }

    /** El JSON canónico sobre el que se calcula el hash. Público para poder recalcularlo en las pruebas. */
    public String canonico(Object contenido) {
        // Se pasa por un árbol de mapas: así un mapa leído de vuelta del JSON da exactamente el mismo texto.
        Object arbol = canonico.readValue(canonico.writeValueAsString(contenido), new TypeReference<Object>() { });
        return canonico.writeValueAsString(arbol);
    }

    // ─── secciones ───────────────────────────────────────────────────────────

    private Map<String, Object> hechos(Map<String, Object> alerta, Map<String, Object> factura, Map<String, Object> contrato,
                                       Map<String, Object> proveedor) {
        String tipo = (String) alerta.get("tipo");
        String sobre = factura != null ? "factura" : contrato != null ? "asignacion" : "proveedor";
        Map<String, Object> regla = new LinkedHashMap<>();
        regla.put("codigo", tipo);
        regla.put("nombre", NOMBRES.getOrDefault(tipo, tipo));
        regla.put("mensaje", tapar((String) alerta.get("evidencia")));

        Map<String, Object> decision = null;
        if (!"abierta".equals(alerta.get("estado"))) {
            decision = new LinkedHashMap<>();
            decision.put("resultado", alerta.get("estado"));
            decision.put("motivo", alerta.get("motivo"));
            decision.put("justificacion", tapar((String) alerta.get("justificacion")));
            decision.put("resueltaEn", fecha(alerta.get("resuelta_en")));
            decision.put("enCascada", alerta.get("motivo") == null
                    ? "sí: se cerró al confirmar otra alerta del mismo caso o por rechazo automático" : "no");
        }

        Map<String, Object> montos = new LinkedHashMap<>();
        if (contrato != null) {
            montos.put("valorContrato", contrato.get("valor"));
            montos.put("cantidadContratada", contrato.get("cantidad"));
            montos.put("precioUnitarioContrato", contrato.get("precio_unitario"));
            montos.put("precioReferencia", contrato.get("precio_referencia"));
        }
        if (factura != null) {
            montos.put("totalFactura", factura.get("total"));
            montos.put("cantidadFacturada", factura.get("cantidad"));
            montos.put("precioUnitarioFactura", factura.get("precio_unitario"));
        }
        if (contrato == null && proveedor != null) {
            montos.put("montoMaximoProveedor", proveedor.get("monto_maximo"));
            montos.put("asignadoAlProveedor", jdbc.queryForObject("""
                    SELECT COALESCE(sum(valor), 0)::bigint FROM asignacion WHERE proveedor_id = ? AND estado IN ('aceptada', 'revision')""",
                    Long.class, proveedor.get("id")));
        }
        montos.put("moneda", "COP (pesos enteros)");

        Map<String, Object> h = new LinkedHashMap<>();
        h.put("resumen", "Alerta #%d (%s) sobre %s, %s. %s".formatted((Long) alerta.get("id"), NOMBRES.getOrDefault(tipo, tipo),
                switch (sobre) {
                    case "factura" -> "la factura #" + factura.get("id") + " del contrato #" + contrato.get("id");
                    case "asignacion" -> "el contrato (asignación) #" + contrato.get("id");
                    default -> "el proveedor #" + alerta.get("proveedor_id");
                }, estadoLegible((String) alerta.get("estado")), regla.get("mensaje")));
        h.put("sobre", sobre);
        h.put("estado", alerta.get("estado"));
        h.put("abiertaEn", fecha(alerta.get("creada_en")));
        h.put("regla", regla);
        h.put("montos", montos);
        h.put("decision", decision);
        h.put("advertencia", "Una alerta señala un riesgo, no un fraude. La decide una persona con justificación.");
        return h;
    }

    private Map<String, Object> partes(Map<String, Object> actor, Map<String, Object> proveedor,
                                       List<Map<String, Object>> comparaciones, List<Map<String, Object>> llamadas) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("entidad", actor == null ? null : mapa("actorId", actor.get("id"), "nombre", actor.get("nombre"), "tipo", actor.get("tipo")));
        p.put("proveedor", proveedor == null ? null : mapa("nit", proveedor.get("nit"), "razonSocial", proveedor.get("razon_social"),
                "ciiu", proveedor.get("ciiu"), "fechaCreacion", fecha(proveedor.get("fecha_creacion")),
                "inscritoEn", fecha(proveedor.get("inscrito_en")), "estado", proveedor.get("estado")));
        // Las demás empresas que cotizaron: solo NIT y razón social.
        Map<String, Object> otras = new LinkedHashMap<>();
        for (Map<String, Object> c : comparaciones) {
            for (Map<String, Object> e : lista(c.get("proveedores"))) {
                if (proveedor == null || !String.valueOf(e.get("nit")).equals(proveedor.get("nit"))) {
                    otras.putIfAbsent(String.valueOf(e.get("nit")), mapa("nit", e.get("nit"), "razonSocial", e.get("razonSocial")));
                }
            }
        }
        p.put("otrasEmpresasQueCotizaron", new ArrayList<>(otras.values()));
        p.put("beneficiarios", mapa("familiasConsultadas", llamadas.stream().map(this::familia).distinct().count(),
                "llamadas", (long) llamadas.size(),
                "codigos", llamadas.stream().map(this::familia).distinct().toList()));
        p.put("datosPersonales", "Sin datos de personas naturales: ni cédulas, ni teléfonos, ni nombres. Las familias van con "
                + "el código seudónimo de la entidad; quien firmó cada movimiento, solo por su rol.");
        return p;
    }

    private Map<String, Object> evidencia(Map<String, Object> alerta, Map<String, Object> factura, Map<String, Object> contrato,
                                          Map<String, Object> proveedor, List<Map<String, Object>> mismoCufe,
                                          List<Map<String, Object>> recibidos, List<Map<String, Object>> llamadas,
                                          List<Map<String, Object>> comparaciones, List<Map<String, Object>> reputacion,
                                          List<Map<String, Object>> hermanas, List<Block> delCaso) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("factura", factura == null ? null : mapa(
                "id", factura.get("id"), "numero", factura.get("numero"), "cufe", factura.get("cufe"),
                "fecha", fecha(factura.get("fecha")), "cantidad", factura.get("cantidad"),
                "precioUnitario", factura.get("precio_unitario"), "total", factura.get("total"), "estado", factura.get("estado"),
                "regla", factura.get("regla"), "verificacion", mapa("dian", factura.get("dian"), "secop", factura.get("secop"),
                        "radian", factura.get("radian")),
                "mismoCufe", mismoCufe.stream().map(f -> mapa("facturaId", f.get("id"), "numero", f.get("numero"),
                        "estado", f.get("estado"), "regla", f.get("regla"), "total", f.get("total"),
                        "creadaEn", fecha(f.get("creada_en")))).toList(),
                "recibidos", mapa("registros", (long) recibidos.size(),
                        "cantidad", recibidos.stream().mapToLong(r -> largo(r.get("cantidad"))).sum(),
                        "detalle", recibidos.stream().map(r -> mapa("id", r.get("id"), "fecha", fecha(r.get("fecha")),
                                "cantidad", r.get("cantidad"), "rol", r.get("rol"))).toList())));
        e.put("contrato", contrato == null ? null : mapa(
                "asignacionId", contrato.get("id"), "item", contrato.get("item"), "unidad", contrato.get("unidad"),
                "cantidad", contrato.get("cantidad"), "precioUnitario", contrato.get("precio_unitario"), "valor", contrato.get("valor"),
                "precioReferencia", contrato.get("precio_referencia"), "municipio", contrato.get("municipio"),
                "acto", tapar((String) contrato.get("acto")), "estado", contrato.get("estado"), "regla", contrato.get("regla"),
                "faltante", contrato.get("faltante"), "faseUrgencia", contrato.get("fase"), "diaEmergencia", contrato.get("dia_emergencia"),
                "justificacionUrgencia", tapar((String) contrato.get("justificacion")), "rolQuePidio", contrato.get("rol"),
                "creadaEn", fecha(contrato.get("creada_en"))));
        e.put("cotizaciones", comparaciones.stream().map(c -> mapa(
                "comparacionId", c.get("id"), "nivel", c.get("nivel"),
                "empresas", lista(c.get("proveedores")).stream().map(x -> mapa("nit", x.get("nit"), "razonSocial", x.get("razonSocial"))).toList(),
                "senales", lista(c.get("senales")).stream().map(s -> mapa("tipo", s.get("tipo"), "empresas", s.get("proveedores"),
                        "evidencia", tapar(String.valueOf(s.get("evidencia"))))).toList(),
                "evidenciaSha256", c.get("huella"),
                "selladaEnBloque", delCaso.stream().filter(b -> b.content().contains(String.valueOf(c.get("huella"))))
                        .map(Block::id).findFirst().orElse(null),
                "creadaEn", fecha(c.get("creada_en")))).toList());
        e.put("llamadas", llamadas.stream().map(l -> mapa(
                "llamadaId", l.get("id"), "familia", familia(l), "simulada", l.get("simulada"),
                "esperado", mapa("cantidad", l.get("cantidad_esperada"), "atributo", l.get("atributo_tipo"),
                        "valor", tapar((String) l.get("atributo_esperado"))),
                "reportado", mapa("cantidad", l.get("cantidad_reportada"), "valor", tapar((String) l.get("atributo_reportado"))),
                "respuesta", l.get("respuesta"), "veredicto", l.get("veredicto"),
                "creadaEn", fecha(l.get("creada_en")), "respondidaEn", fecha(l.get("respondida_en")))).toList());
        e.put("reportesCiudadanos", reportesCiudadanos(contrato));
        e.put("reputacion", proveedor == null ? null : mapa(
                "puntajeActual", reputacion.isEmpty() ? 100L : largo(reputacion.getLast().get("puntaje")),
                "eventos", reputacion.stream().map(r -> mapa("eventoId", r.get("id"), "origen", r.get("origen"), "tipo", r.get("tipo"),
                        "delta", r.get("delta"), "puntaje", r.get("puntaje"), "detalle", tapar((String) r.get("detalle")),
                        "creadoEn", fecha(r.get("creado_en")))).toList()));
        e.put("proveedorVerificacion", proveedor == null || proveedor.get("fuente") == null ? null : mapa(
                "fuente", proveedor.get("fuente"), "contratosPrevios", proveedor.get("contratos"),
                "matricula", fecha(proveedor.get("matricula")), "multas", proveedor.get("multas"),
                "mismaDireccion", proveedor.get("misma_direccion"), "sanciones", proveedor.get("sanciones"),
                "corte", fecha(proveedor.get("corte"))));
        e.put("otrasAlertasDelCaso", hermanas.stream().map(a -> mapa("alertaId", a.get("id"), "tipo", a.get("tipo"),
                "estado", a.get("estado"), "motivo", a.get("motivo"), "creadaEn", fecha(a.get("creada_en")))).toList());
        return e;
    }

    /** Solo conteos por tipo, del municipio del contrato: los textos de los reportes no salen. */
    private Map<String, Object> reportesCiudadanos(Map<String, Object> contrato) {
        if (contrato == null) {
            return null;
        }
        String municipio = String.valueOf(contrato.get("municipio")).split(",", 2)[0].strip();
        Map<String, Object> porTipo = new LinkedHashMap<>();
        jdbc.query("""
                SELECT tipo, sum(reportes)::bigint AS n FROM veeduria_alerta
                WHERE lower(municipio) = lower(?) GROUP BY tipo ORDER BY tipo""",
                rs -> {
                    porTipo.put(rs.getString("tipo"), rs.getLong("n"));
                }, municipio);
        return mapa("municipio", municipio, "reportes", porTipo.values().stream().mapToLong(v -> (Long) v).sum(),
                "porTipo", porTipo, "nota", "Reportes ciudadanos sin verificar (veeduría). Solo conteos: ni textos, ni ubicaciones, ni quién reportó.");
    }

    private List<Map<String, Object>> lineaDeTiempo(Map<String, Object> alerta, Map<String, Object> factura,
                                                    Map<String, Object> contrato, List<Map<String, Object>> mismoCufe,
                                                    List<Map<String, Object>> recibidos, List<Map<String, Object>> llamadas,
                                                    List<Map<String, Object>> comparaciones, List<Map<String, Object>> reputacion) {
        record Evento(Instant cuando, String que) {
        }
        List<Evento> eventos = new ArrayList<>();
        if (contrato != null) {
            eventos.add(new Evento(instante(contrato.get("creada_en")), "Contrato (asignación) #%s %s por %s: %s %s de «%s».".formatted(
                    contrato.get("id"), contrato.get("estado"), contrato.get("rol"), contrato.get("cantidad"), contrato.get("unidad"),
                    contrato.get("item"))));
        }
        comparaciones.forEach(c -> eventos.add(new Evento(instante(c.get("creada_en")),
                "Comparación de cotizaciones #%s en %s.".formatted(c.get("id"), c.get("nivel")))));
        mismoCufe.forEach(f -> eventos.add(new Evento(instante(f.get("creada_en")), "Factura #%s con el mismo CUFE, %s%s.".formatted(
                f.get("id"), f.get("estado"), f.get("regla") == null ? "" : " (regla " + f.get("regla") + ")"))));
        if (factura != null) {
            eventos.add(new Evento(instante(factura.get("creada_en")), "Factura #%s (número %s) %s.".formatted(
                    factura.get("id"), factura.get("numero"), factura.get("estado"))));
        }
        eventos.add(new Evento(instante(alerta.get("creada_en")), "Se abre la alerta #%s (%s).".formatted(alerta.get("id"), alerta.get("tipo"))));
        recibidos.forEach(r -> eventos.add(new Evento(instante(r.get("fecha")), "Recibido #%s: %s unidades, confirmado por %s.".formatted(
                r.get("id"), r.get("cantidad"), r.get("rol")))));
        llamadas.stream().filter(l -> l.get("respondida_en") != null).forEach(l -> eventos.add(new Evento(instante(l.get("respondida_en")),
                "Llamada #%s a la familia %s: %s%s.".formatted(l.get("id"), familia(l), l.get("respuesta"),
                        l.get("veredicto") == null ? "" : " (" + l.get("veredicto") + ")"))));
        reputacion.forEach(r -> eventos.add(new Evento(instante(r.get("creado_en")), "Reputación del proveedor: %s %s, queda en %s.".formatted(
                r.get("origen"), r.get("tipo"), r.get("puntaje")))));
        if (alerta.get("resuelta_en") != null) {
            eventos.add(new Evento(instante(alerta.get("resuelta_en")), "Alerta %s%s.".formatted(alerta.get("estado"),
                    alerta.get("motivo") == null ? " en cascada" : " (motivo: " + alerta.get("motivo") + ")")));
        }
        return eventos.stream().sorted(Comparator.comparing(Evento::cuando, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(ev -> mapa("fecha", ev.cuando() == null ? null : ev.cuando().toString(), "evento", ev.que())).toList();
    }

    private Map<String, Object> custodia(List<Block> delCaso, Verification verificacion) {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("algoritmo", "hash = SHA-256(prevHash + \"|\" + contenido + \"|\" + creadoEn), en hexadecimal; creadoEn en ISO-8601 UTC");
        c.put("bloques", delCaso.stream().map(b -> {
            String visible = taparBloque(b.content());
            boolean recalculado = ChainHasher.hash(b.prevHash(), b.content(), b.createdAt()).equals(b.hash());
            return mapa("id", b.id(), "creadoEn", b.createdAt().toString(), "prevHash", b.prevHash(), "hash", b.hash(),
                    "contenido", visible, "contenidoTapado", !visible.equals(b.content()), "hashRecalculadoCoincide", recalculado);
        }).toList());
        c.put("verificacionCadenaCompleta", mapa("valida", verificacion.valid(), "bloques", (long) verificacion.blocks(),
                "rotaEnBloque", verificacion.brokenAt(),
                "alcance", "Se recalculó la cadena entera desde el génesis y se comparó la huella del estado de los datos con la del último bloque."));
        c.put("selloExterno", selloExterno(delCaso));
        return c;
    }

    /**
     * Sellos de tiempo externos (RFC 3161), si otra parte del sistema los guarda en una tabla `sello*`. Se detecta en
     * el momento: sin la tabla, o sin un sello que cubra los bloques del caso, se dice «sin sello externo». Un sello que
     * cubre un bloque posterior también cubre los del caso, porque cada bloque encadena al anterior.
     */
    private Object selloExterno(List<Block> delCaso) {
        if (delCaso.isEmpty()) {
            return "sin sello externo";
        }
        long ultimo = delCaso.getLast().id();
        Set<String> hashes = new LinkedHashSet<>();
        delCaso.forEach(b -> hashes.add(b.hash()));
        List<Map<String, Object>> encontrados = new ArrayList<>();
        try {
            List<String> tablas = jdbc.queryForList("""
                    SELECT table_name FROM information_schema.tables
                    WHERE table_schema = current_schema() AND table_name LIKE 'sello%' ORDER BY table_name""", String.class);
            for (String tabla : tablas) {
                if (!NOMBRE_TABLA.matcher(tabla).matches()) {
                    continue;
                }
                for (String fila : jdbc.queryForList("SELECT to_jsonb(s)::text FROM " + tabla + " s LIMIT 5000", String.class)) {
                    Map<String, Object> datos = canonico.readValue(fila, new TypeReference<Map<String, Object>>() { });
                    if (cubre(datos, ultimo, hashes)) {
                        Map<String, Object> resumen = new LinkedHashMap<>();
                        resumen.put("tabla", tabla);
                        datos.forEach((k, v) -> resumen.put(k, v instanceof String s && s.length() > 160
                                ? "(%d caracteres; completo en la tabla %s)".formatted(s.length(), tabla) : v));
                        encontrados.add(resumen);
                    }
                }
            }
        } catch (RuntimeException e) {
            return "sin sello externo (no se pudo leer la tabla de sellos: " + e.getClass().getSimpleName() + ")";
        }
        return encontrados.isEmpty() ? "sin sello externo" : encontrados.stream().limit(5).toList();
    }

    private static boolean cubre(Map<String, Object> fila, long ultimoBloque, Set<String> hashes) {
        for (Map.Entry<String, Object> e : fila.entrySet()) {
            String clave = e.getKey().toLowerCase(java.util.Locale.ROOT);
            Object v = e.getValue();
            if (v instanceof String s && hashes.stream().anyMatch(s::contains)) {
                return true;
            }
            if (v instanceof Number n && (clave.contains("bloque") || clave.contains("block") || clave.contains("ledger"))
                    && n.longValue() >= ultimoBloque) {
                return true;
            }
        }
        return false;
    }

    // ─── utilidades ──────────────────────────────────────────────────────────

    private static boolean menciona(String contenido, Set<String> citas) {
        Matcher m = MENCION.matcher(contenido);
        while (m.find()) {
            String tipo = m.group(1).replace('ó', 'o');
            if (citas.contains(tipo + "#" + m.group(2))) {
                return true;
            }
        }
        return false;
    }

    /** El texto libre, sin cédulas, teléfonos ni correos. */
    static String tapar(String texto) {
        return texto == null ? null : RedactorPii.redactar(texto);
    }

    static String taparBloque(String contenido) {
        return tapar(QUIEN.matcher(contenido).replaceAll("| quien [persona tapada] "));
    }

    /** El código de la familia. Si parece un número de documento, va su huella corta en su lugar. */
    private String familia(Map<String, Object> llamada) {
        String f = (String) llamada.get("familia");
        if (f == null) {
            return "#" + llamada.get("id");
        }
        return DIGITOS_LARGOS.matcher(f).find() ? "familia-" + sha256(f).substring(0, 10) : f;
    }

    private static Map<String, Object> cita(String norma, String articulo, String tema, String relacion, String estado, String fuente) {
        return mapa("norma", norma, "articulo", articulo, "tema", tema, "relacionConElCaso", relacion, "estado", estado, "fuente", fuente);
    }

    /** LinkedHashMap con nulos permitidos, en el orden dado. Los valores se normalizan a tipos de JSON. */
    private static Map<String, Object> mapa(Object... pares) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < pares.length; i += 2) {
            m.put((String) pares[i], normalizar(pares[i + 1]));
        }
        return m;
    }

    private static Object normalizar(Object v) {
        return switch (v) {
            case null -> null;
            case Integer i -> i.longValue();
            case Short s -> s.longValue();
            case Timestamp t -> t.toInstant().toString();
            case OffsetDateTime o -> o.toInstant().toString();
            case java.sql.Date d -> d.toLocalDate().toString();
            case java.math.BigDecimal b -> b.toPlainString();
            case Collection<?> c -> c.stream().map(ExpedienteService::normalizar).toList();
            default -> v;
        };
    }

    private List<Map<String, Object>> lista(Object jsonb) {
        if (jsonb == null) {
            return List.of();
        }
        String texto = jsonb.toString();   // el PGobject del jsonb devuelve su texto
        return canonico.readValue(texto, new TypeReference<List<Map<String, Object>>>() { });
    }

    private static Long largo(Object v) {
        return v == null ? null : ((Number) v).longValue();
    }

    private static String fecha(Object v) {
        Object n = normalizar(v);
        return n == null ? null : n.toString();
    }

    private static Instant instante(Object v) {
        return switch (v) {
            case null -> null;
            case Timestamp t -> t.toInstant();
            case OffsetDateTime o -> o.toInstant();
            case java.sql.Date d -> d.toLocalDate().atStartOfDay(java.time.ZoneId.of("America/Bogota")).toInstant();
            default -> null;
        };
    }

    private static String estadoLegible(String estado) {
        return switch (estado) {
            case "abierta" -> "abierta (sin decidir)";
            case "liberada" -> "liberada por el supervisor";
            default -> "confirmada por el supervisor";
        };
    }

    static String sha256(String texto) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("toda JVM trae SHA-256", e);
        }
    }
}
