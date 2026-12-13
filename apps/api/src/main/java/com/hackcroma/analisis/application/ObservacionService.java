package com.hackcroma.analisis.application;

import com.hackcroma.analisis.AnalisisModule;
import com.hackcroma.analisis.infrastructure.persistence.AnalisisDb;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Modo observación SECOP: señales sobre TODOS los contratos del warehouse que la plataforma no bloquea, solo muestra.
 *
 * <p>La plataforma tiene dos modos. En el <b>control preventivo</b> (cupo, facturas, pagos) una regla frena o retiene
 * la operación antes de que salga el dinero, y solo aplica a lo que pasa por la plataforma. En la <b>observación</b> se
 * miran los contratos que ya están en SECOP, de cualquier entidad: no hay nada que frenar, solo señales para revisar.
 * Ninguna señal afirma que haya algo irregular.
 *
 * <p>Tres señales, todas con consultas cortas y con LIMIT:
 * <ul>
 *   <li>Posible fraccionamiento: tres o más contratos de mínima o menor cuantía de la misma entidad con el mismo
 *       proveedor y la misma clase UNSPSC en un mes, desde el sismo. Una lectura de core.fact_contrato.</li>
 *   <li>Concentración por entidad: HHI del año en mart.v_concentracion_proveedor (materializada), y el proveedor con
 *       la mayor parte, que se busca solo para las entidades de la lista (índice por entidad y fecha).</li>
 *   <li>Concentración por municipio: HHI de lo contratado desde el sismo en el municipio de la entidad, en la misma
 *       lectura que el fraccionamiento.</li>
 * </ul>
 * El resultado se guarda una hora por departamento y límite.
 */
@Service
@AnalisisModule
public class ObservacionService {

    /** Mismo inicio que la máquina del tiempo: la ventana corta empieza el día del sismo. */
    public static final LocalDate DESDE = ContrafactualService.SISMO;
    private static final Duration TTL = Duration.ofHours(1);
    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    private static final int MAX_LIMIT = 100;
    /** El warehouse guarda el departamento en mayúsculas y sin tildes (construir_core.py, macro up). */
    private static final Pattern DEPARTAMENTO = Pattern.compile("[A-Z][A-Z .,'()-]{1,59}");
    /** Un NIT de entidad como lo deja construir_core.py: solo dígitos. Solo esto se escribe dentro del SQL. */
    private static final Pattern NIT = Pattern.compile("\\d{1,15}");
    private static final ObjectMapper JSON = JsonMapper.builder().build();

    /** Umbrales de la concentración: por debajo, una entidad o un municipio pequeños dan HHI alto sin decir nada. */
    static final int MIN_PROVEEDORES = 5;
    static final long MIN_VALOR = 1_000_000_000L;
    /** HHI desde 2.500: mercado muy concentrado (guía de fusiones de EE. UU. de 2010, la que usa la SIC como referencia). */
    static final int HHI_ALTO = 2_500;

    public static final String ETIQUETA = "Observación: no bloquea";

    public static final List<Map<String, String>> CONTROL_PREVENTIVO = List.of(
            Map.of("regla", "C1 y C2", "que_hace", "Bloquea la asignación si el rubro o el actor no tienen saldo"),
            Map.of("regla", "P1, P2 y P3", "que_hace", "Bloquea al proveedor no aprobado, por encima de su monto máximo o con mala reputación en las entregas"),
            Map.of("regla", "U1 a U3", "que_hace", "Bloquea la contratación directa por fuera de la fase de la urgencia"),
            Map.of("regla", "Sobreprecio y colusión", "que_hace", "Retiene la asignación para que una persona la revise"),
            Map.of("regla", "F1 a F9", "que_hace", "Bloquea la factura duplicada, de otro NIT, inexistente o anulada en la DIAN, o mayor que el contrato"),
            Map.of("regla", "Recibido y llamada", "que_hace", "Retiene el pago hasta que alguien confirme la entrega"));

    static final String METODOLOGIA = "Datos abiertos de SECOP I y II en el warehouse (docs/datos.md), solo empresas. "
            + "Fraccionamiento: tres o más contratos de mínima o menor cuantía firmados el mismo mes, por la misma "
            + "entidad, con el mismo proveedor y la misma clase UNSPSC (los primeros 6 dígitos; sin código cuentan juntos), "
            + "desde el 10 de agosto de 2026. El warehouse no trae el umbral de cuantía de cada entidad, así que no se "
            + "puede decir cuánto le faltó a cada contrato para pasar a otra modalidad: la señal es la repetición. "
            + "Concentración: índice HHI (0 a 10.000) de lo contratado por proveedor, por entidad en el año "
            + "(mart.v_concentracion_proveedor) y por municipio de la entidad desde el sismo; solo con " + MIN_PROVEEDORES
            + " proveedores o más y $1.000 millones o más, y desde " + HHI_ALTO + " (muy concentrado). Una señal no "
            + "afirma que haya algo irregular: hay razones normales para todas (un solo proveedor en la zona, compras "
            + "de urgencia, contratos marco).";

    private final AnalisisDb db;
    private final Map<String, Calculo> cache = new HashMap<>();

    private record Calculo(Map<String, Object> resultado, Instant en) {
    }

    public ObservacionService(AnalisisDb db) {
        this.db = db;
    }

    /** Sincronizado como la máquina del tiempo: la lectura de contratos pesa y no vale la pena hacerla dos veces. */
    public synchronized Map<String, Object> observar(String departamentoCrudo, int limitCrudo) {
        String departamento = normalizarDepartamento(departamentoCrudo);
        int limit = Math.clamp(limitCrudo, 1, MAX_LIMIT);
        String llave = departamento + "|" + limit;
        Calculo c = cache.get(llave);
        if (c == null || c.en().isBefore(Instant.now().minus(TTL))) {
            Map<String, Object> r = consultar(departamento, limit);
            // Si una parte falló, no se guarda: el próximo intento la vuelve a pedir.
            if (!r.containsKey("incompleto")) {
                cache.put(llave, new Calculo(r, Instant.now()));
            }
            return r;
        }
        return c.resultado();
    }

    /** «Quindío» y «quindio» son QUINDIO, como en el warehouse. Vacío es todo el país. */
    public static String normalizarDepartamento(String crudo) {
        if (crudo == null || crudo.isBlank()) {
            return null;
        }
        String d = Normalizer.normalize(crudo.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (!DEPARTAMENTO.matcher(d).matches()) {
            throw new IllegalArgumentException("el departamento va con letras, por ejemplo Quindío o Risaralda");
        }
        return d;
    }

    private Map<String, Object> consultar(String departamento, int limit) {
        LocalDate hoy = LocalDate.now(BOGOTA);
        Map<String, Object> p = new HashMap<>();
        p.put("d", departamento);
        Map<String, Object> tiempos = new LinkedHashMap<>();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("modo", "observacion");
        out.put("etiqueta", ETIQUETA);
        out.put("departamento", departamento);
        out.put("desde", DESDE.toString());
        out.put("hasta", hoy.toString());

        // 1. Una sola lectura de contratos desde el sismo: fraccionamiento y concentración por municipio.
        long t0 = System.nanoTime();
        try {
            Map<String, Object> fila = db.one(sqlContratos(departamento, hoy, limit), p).orElse(Map.of());
            out.put("fraccionamiento", leerJson(fila.get("fraccionamiento")));
            out.put("fraccionamiento_grupos", numero(fila.get("grupos")));
            out.put("concentracion_municipio", leerJson(fila.get("municipios")));
        } catch (DataAccessException e) {
            LoggerFactory.getLogger(getClass()).warn("observación: la lectura de contratos falló: {}", e.getMessage());
            out.put("fraccionamiento", List.of());
            out.put("concentracion_municipio", List.of());
            out.put("incompleto", "La lectura de contratos del warehouse falló o no respondió a tiempo; se muestra solo la "
                    + "concentración por entidad. Intenta de nuevo en un momento.");
        }
        tiempos.put("contratos", (System.nanoTime() - t0) / 1_000_000);

        // 2. Concentración por entidad, de la vista materializada.
        long t1 = System.nanoTime();
        List<Map<String, Object>> entidades = new ArrayList<>(db.list(sqlEntidades(departamento, hoy.getYear()), withLimit(p, limit)));
        tiempos.put("entidades", (System.nanoTime() - t1) / 1_000_000);

        // 3. Quién es el proveedor con la mayor parte, solo para esas entidades.
        long t2 = System.nanoTime();
        String nits = entidades.stream().map(e -> String.valueOf(e.get("nit_entidad"))).filter(n -> NIT.matcher(n).matches())
                .distinct().map(n -> "'" + n + "'").collect(Collectors.joining(","));
        if (!nits.isEmpty()) {
            Map<Object, Map<String, Object>> top = new HashMap<>();
            db.list(sqlTop(nits, hoy.getYear()), Map.of()).forEach(t -> top.put(t.get("nit_entidad"), t));
            for (Map<String, Object> e : entidades) {
                Map<String, Object> t = top.get(e.get("nit_entidad"));
                if (t != null) {
                    e.put("proveedor_top", t.get("proveedor"));
                    e.put("doc_proveedor_top", t.get("doc_proveedor"));
                    e.put("contratos_top", t.get("contratos"));
                }
            }
        }
        tiempos.put("proveedor_top", (System.nanoTime() - t2) / 1_000_000);
        out.put("concentracion_entidad", entidades);
        out.put("anno_concentracion_entidad", hoy.getYear());

        out.put("control_preventivo", CONTROL_PREVENTIVO);
        out.put("metodologia", METODOLOGIA);
        out.put("tiempos_ms", tiempos);
        out.put("calculado_en", Instant.now().toString());
        return out;
    }

    /**
     * Las fechas van escritas (son LocalDate, no texto del usuario) y el departamento como parámetro. Una sola lectura
     * de core.fact_contrato materializada; de ahí salen las dos listas como JSON, ya con su LIMIT. El corte del
     * arreglo va con espacios ({@code [1 : 10]}): pegado, Spring leería {@code :10} como un parámetro.
     */
    static String sqlContratos(String departamento, LocalDate hoy, int limit) {
        return """
                WITH c AS MATERIALIZED (
                  SELECT nit_entidad, entidad, departamento, municipio, doc_proveedor, proveedor, modalidad,
                         left(unspsc, 6) AS clase, fecha_firma, valor, id_contrato, url
                  FROM core.fact_contrato
                  WHERE fecha_firma >= DATE '%1$s' AND fecha_firma <= DATE '%2$s' AND valor > 0 AND doc_proveedor IS NOT NULL%3$s
                ), frac AS (
                  SELECT nit_entidad, max(entidad) AS entidad, max(departamento) AS departamento, max(municipio) AS municipio,
                         doc_proveedor, max(proveedor) AS proveedor, clase, date_trunc('month', fecha_firma)::date AS mes,
                         max(modalidad) AS modalidad, count(*) AS contratos, sum(valor) AS valor_total, max(valor) AS valor_max,
                         min(fecha_firma) AS primera_firma, max(fecha_firma) AS ultima_firma,
                         (array_agg(id_contrato ORDER BY fecha_firma, id_contrato))[1 : 10] AS ids_contrato,
                         (array_agg(url ORDER BY fecha_firma, id_contrato))[1] AS url
                  FROM c
                  WHERE modalidad ILIKE '%%nima cuant%%' OR modalidad ILIKE '%%menor cuant%%'
                  GROUP BY nit_entidad, doc_proveedor, clase, date_trunc('month', fecha_firma)
                  HAVING count(*) >= 3
                ), fr AS (
                  SELECT * FROM frac ORDER BY contratos DESC, valor_total DESC, nit_entidad, doc_proveedor LIMIT %4$d
                ), s AS (
                  SELECT departamento, municipio, doc_proveedor, max(proveedor) AS proveedor, sum(valor) AS v, count(*) AS n
                  FROM c WHERE municipio IS NOT NULL GROUP BY 1, 2, 3
                ), t AS (
                  SELECT departamento, municipio, sum(v) AS total, count(*) AS proveedores, sum(n) AS contratos FROM s GROUP BY 1, 2
                  HAVING count(*) >= %5$d AND sum(v) >= %6$d
                ), mu AS (
                  SELECT t.departamento, t.municipio, t.proveedores, t.contratos, t.total,
                         round(sum((s.v / t.total * 100) ^ 2)) AS hhi, max(s.v) / t.total AS share_top1,
                         (array_agg(s.proveedor ORDER BY s.v DESC))[1] AS proveedor_top,
                         (array_agg(s.doc_proveedor ORDER BY s.v DESC))[1] AS doc_proveedor_top
                  FROM s JOIN t USING (departamento, municipio)
                  GROUP BY 1, 2, 3, 4, 5
                  HAVING round(sum((s.v / t.total * 100) ^ 2)) >= %7$d
                  ORDER BY hhi DESC, t.total DESC LIMIT %4$d
                )
                SELECT (SELECT count(*) FROM frac) AS grupos,
                       (SELECT coalesce(json_agg(fr ORDER BY fr.contratos DESC, fr.valor_total DESC), '[]') FROM fr) AS fraccionamiento,
                       (SELECT coalesce(json_agg(mu ORDER BY mu.hhi DESC, mu.total DESC), '[]') FROM mu) AS municipios
                """.formatted(DESDE, hoy, departamento == null ? "" : "\n    AND departamento = :d",
                limit, MIN_PROVEEDORES, MIN_VALOR, HHI_ALTO);
    }

    /** Vista materializada (una fila por entidad y año): el filtro por departamento va por core.dim_entidad (índice por nit). */
    static String sqlEntidades(String departamento, int anno) {
        return """
                SELECT v.nit_entidad, coalesce(v.entidad, e.nombre) AS entidad, e.departamento, e.municipio, v.anno,
                       v.proveedores, v.total, v.hhi, v.share_top1
                FROM mart.v_concentracion_proveedor v
                LEFT JOIN core.dim_entidad e ON e.nit = v.nit_entidad
                WHERE v.anno = %1$d AND v.proveedores >= %2$d AND v.total >= %3$d AND v.hhi >= %4$d%5$s
                ORDER BY v.hhi DESC, v.total DESC
                LIMIT :limit
                """.formatted(anno, MIN_PROVEEDORES, MIN_VALOR, HHI_ALTO, departamento == null ? "" : " AND e.departamento = :d");
    }

    /** El proveedor con más valor en el año, solo para las entidades de la lista (literales validados con {@link #NIT}). */
    static String sqlTop(String nits, int anno) {
        return """
                SELECT DISTINCT ON (nit_entidad) nit_entidad, doc_proveedor, max(proveedor) AS proveedor, count(*) AS contratos,
                       sum(valor) AS valor
                FROM core.fact_contrato
                WHERE nit_entidad IN (%1$s) AND fecha_firma >= DATE '%2$d-01-01' AND fecha_firma < DATE '%3$d-01-01'
                  AND valor > 0 AND doc_proveedor IS NOT NULL
                GROUP BY nit_entidad, doc_proveedor
                ORDER BY nit_entidad, sum(valor) DESC
                """.formatted(nits, anno, anno + 1);
    }

    private static Map<String, Object> withLimit(Map<String, Object> p, int limit) {
        Map<String, Object> m = new HashMap<>(p);
        m.put("limit", limit);
        return m;
    }

    /** json_agg llega como texto (AnalisisDb convierte el PGobject); vacío o nulo es una lista vacía. */
    static List<Map<String, Object>> leerJson(Object v) {
        if (v == null || v.toString().isBlank()) {
            return List.of();
        }
        return JSON.readValue(v.toString(), new TypeReference<List<Map<String, Object>>>() {
        });
    }

    private static long numero(Object n) {
        return n instanceof Number x ? x.longValue() : 0;
    }
}
