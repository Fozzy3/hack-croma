package com.hackcroma.analisis.application;

import com.hackcroma.analisis.AnalisisModule;
import com.hackcroma.analisis.infrastructure.persistence.AnalisisDb;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/**
 * R10. Responde sobre contratos, proveedores y avisos de SECOP con datos abiertos ya cargados en el warehouse
 * (schemas core y mart, ver docs/datos.md). Devuelve hechos y comparaciones, nunca un "es sospechoso".
 * Cada respuesta trae la fecha de corte de las tablas que usó.
 */
@Service
@AnalisisModule
public class AnalisisService {

    private static final Pattern CONTRATO = Pattern.compile("^(CO1\\.[A-Z]+\\.\\d+|S1-\\d+)$");
    private static final Pattern AVISO = Pattern.compile("^CO1\\.[A-Z]+\\.\\d+$");
    private static final int MAX_LIMIT = 200;

    private final AnalisisDb db;
    private volatile List<Map<String, Object>> sismo;
    private volatile Instant sismoLeido;

    public AnalisisService(AnalisisDb db) {
        this.db = db;
    }

    /** Solo empresas: 9 dígitos que empiezan por 8 o 9. Si viene con dígito de verificación, se quita. */
    public static String normalizarNit(String nit) {
        String d = nit == null ? "" : nit.replaceAll("[^0-9]", "").replaceFirst("^0+", "");
        if (d.length() == 10 && (d.charAt(0) == '8' || d.charAt(0) == '9')) {
            d = d.substring(0, 9);
        }
        if (d.length() != 9 || (d.charAt(0) != '8' && d.charAt(0) != '9')) {
            throw new IllegalArgumentException("NIT de empresa inválido: se esperan 9 dígitos que empiecen por 8 o 9");
        }
        return d;
    }

    public static String validarContrato(String id) {
        String v = id == null ? "" : id.trim().toUpperCase();
        if (!CONTRATO.matcher(v).matches()) {
            throw new IllegalArgumentException("id de contrato inválido: se espera CO1.PCCNTR.123 o S1-123");
        }
        return v;
    }

    public static String validarAviso(String codigo) {
        String v = codigo == null ? "" : codigo.trim().toUpperCase();
        if (!AVISO.matcher(v).matches()) {
            throw new IllegalArgumentException("código de aviso inválido: se espera CO1.NTC.123");
        }
        return v;
    }

    public Map<String, Object> estado() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("configurado", db.configurada());
        out.put("tablas", db.list("SELECT tabla, filas, fuente, fecha_corte FROM core.corte ORDER BY tabla", Map.of()));
        return out;
    }

    public Optional<Map<String, Object>> contrato(String idCrudo) {
        String id = validarContrato(idCrudo);
        Map<String, Object> p = Map.of("id", id);
        Optional<Map<String, Object>> c = db.one("SELECT * FROM core.fact_contrato WHERE id_contrato = :id", p);
        if (c.isEmpty()) {
            return Optional.empty();
        }
        Map<String, Object> contrato = c.get();
        Object nit = contrato.get("doc_proveedor");

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("contrato", contrato);
        out.put("proveedor", nit == null ? null
                : db.one("SELECT * FROM core.dim_proveedor WHERE documento = :nit", Map.of("nit", nit)).orElse(null));
        out.put("fuentes", db.list("SELECT fuente, valor, bpin FROM core.fact_fuente WHERE id_contrato = :id ORDER BY valor DESC", p));
        out.put("facturas", db.list("""
                SELECT id_pago, numero_factura, fecha_factura, valor_total, estado, pago_confirmado
                FROM core.fact_factura WHERE id_contrato = :id ORDER BY fecha_factura""", p));
        out.put("pagos", db.list("""
                SELECT id_pago, numero_factura, cufe, fecha_emision, fecha_pago, valor_total, estado
                FROM core.fact_pago WHERE id_contrato = :id ORDER BY fecha_emision""", p));
        out.put("adiciones", db.list("SELECT tipo, descripcion, fecha, valor, dias FROM core.fact_adicion WHERE id_contrato = :id ORDER BY fecha", p));
        out.put("proceso", db.one("""
                SELECT id_proceso, modalidad, fecha_publicacion, precio_base, valor_adjudicado, invitados, respuestas, oferentes_unicos
                FROM core.fact_proceso WHERE id_contrato = :id LIMIT 1""", p).orElse(null));
        out.put("hechos", hechosContrato(id, contrato));
        out.put("corte", corte("fact_contrato", "fact_factura", "fact_pago", "fact_adicion", "dim_proveedor"));
        return Optional.of(out);
    }

    private Map<String, Object> hechosContrato(String id, Map<String, Object> contrato) {
        Map<String, Object> p = Map.of("id", id);
        Map<String, Object> h = new LinkedHashMap<>();
        h.putAll(db.one("""
                SELECT (SELECT count(*) FROM core.fact_factura WHERE id_contrato = :id) AS facturas,
                       (SELECT sum(valor_total) FROM core.fact_factura WHERE id_contrato = :id) AS facturado,
                       (SELECT sum(valor) FROM core.fact_adicion WHERE id_contrato = :id) AS adiciones_registradas,
                       (SELECT count(*) FROM core.fact_pago x JOIN mart.v_cufe_duplicado d USING (cufe) WHERE x.id_contrato = :id) AS pagos_con_cufe_repetido
                """, p).orElse(Map.of()));
        db.one("SELECT mediana, veces_mediana FROM mart.v_precio_atipico WHERE id_contrato = :id", p)
                .ifPresent(r -> h.put("valor_vs_mediana_unspsc", r));
        Object nit = contrato.get("doc_proveedor");
        if (nit != null) {
            h.putAll(db.one("""
                    SELECT p.fecha_matricula, (CAST(:firma AS date) - p.fecha_matricula) AS dias_matricula_a_firma, p.n_multas,
                           p.primer_contrato, p.n_contratos,
                           (SELECT empresas - 1 FROM mart.v_direccion_repetida d WHERE :nit = ANY (d.nits) LIMIT 1) AS otras_empresas_misma_direccion
                    FROM core.dim_proveedor p WHERE p.documento = :nit""",
                    params("nit", nit, "firma", contrato.get("fecha_firma"))).orElse(Map.of()));
        }
        return h;
    }

    public Optional<Map<String, Object>> proveedor(String nitCrudo) {
        String nit = normalizarNit(nitCrudo);
        Map<String, Object> p = Map.of("nit", nit);
        Optional<Map<String, Object>> prov = db.one("SELECT * FROM core.dim_proveedor WHERE documento = :nit", p);
        if (prov.isEmpty()) {
            return Optional.empty();
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("proveedor", prov.get());
        out.put("resumen", db.one("""
                SELECT count(*) AS contratos, sum(valor) AS valor, count(DISTINCT nit_entidad) AS entidades,
                       min(fecha_firma) AS primer_contrato, max(fecha_firma) AS ultimo_contrato,
                       sum(CASE WHEN modalidad ILIKE '%directa%' THEN valor END) / nullif(sum(valor), 0) AS fraccion_directa
                FROM core.fact_contrato WHERE doc_proveedor = :nit""", p).orElse(null));
        out.put("entidades", db.list("""
                SELECT nit_entidad, max(entidad) AS entidad, count(*) AS contratos, sum(valor) AS valor
                FROM core.fact_contrato WHERE doc_proveedor = :nit GROUP BY 1 ORDER BY valor DESC NULLS LAST LIMIT 10""", p));
        out.put("contratos_recientes", db.list("""
                SELECT id_contrato, sistema, entidad, modalidad, objeto, fecha_firma, valor, url
                FROM core.fact_contrato WHERE doc_proveedor = :nit ORDER BY fecha_firma DESC NULLS LAST LIMIT 20""", p));
        out.put("multas", db.list("SELECT entidad, numero_contrato, resolucion, valor_sancion, fecha_firmeza FROM core.fact_multa WHERE doc_proveedor = :nit", p));
        out.put("misma_direccion", db.list("""
                SELECT d.direccion, d.municipio, d.nits, d.nombres FROM mart.v_direccion_repetida d WHERE :nit = ANY (d.nits)""", p));
        out.put("corte", corte("fact_contrato", "dim_proveedor", "fact_multa"));
        return Optional.of(out);
    }

    /** R11: un aviso de SECOP II puede tener varios contratos; la extensión muestra la lista para elegir. */
    public Map<String, Object> aviso(String codigoCrudo) {
        String codigo = validarAviso(codigoCrudo);
        Map<String, Object> p = Map.of("c", codigo);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("codigo", codigo);
        out.put("procesos", db.list("""
                SELECT id_proceso, entidad, modalidad, estado, fecha_publicacion, precio_base, valor_adjudicado, oferentes_unicos, proveedor, url
                FROM core.fact_proceso WHERE notice_uid = :c""", p));
        out.put("contratos", db.list("""
                SELECT c.id_contrato, c.entidad, c.proveedor, c.doc_proveedor, c.objeto, c.fecha_firma, c.valor, c.estado, c.url
                FROM core.fact_contrato c
                WHERE c.notice_uid = :c
                   OR c.id_contrato IN (SELECT id_contrato FROM core.fact_proceso WHERE notice_uid = :c AND id_contrato IS NOT NULL)
                ORDER BY c.fecha_firma""", p));
        out.put("corte", corte("fact_contrato", "fact_proceso"));
        return out;
    }

    /** Búsqueda libre para la extensión cuando la URL no trae el aviso: id de contrato o NIT. */
    public List<Map<String, Object>> buscar(String q) {
        String v = q == null ? "" : q.trim();
        if (CONTRATO.matcher(v.toUpperCase()).matches()) {
            return db.list("SELECT id_contrato, entidad, proveedor, objeto, fecha_firma, valor FROM core.fact_contrato WHERE id_contrato = :id",
                    Map.of("id", v.toUpperCase()));
        }
        return db.list("""
                SELECT id_contrato, entidad, proveedor, objeto, fecha_firma, valor FROM core.fact_contrato
                WHERE doc_proveedor = :nit ORDER BY fecha_firma DESC NULLS LAST LIMIT 50""", Map.of("nit", normalizarNit(v)));
    }

    /**
     * Contratos del sismo del 10 de agosto de 2026 (filtro de docs/requerimientos.md §6), de SECOP I y II.
     * El warehouse tarda unos 8 segundos en filtrarlos: se leen una vez por hora y el resumen se hace aquí.
     */
    public Map<String, Object> sismo(String departamento, int limit, int offset) {
        List<Map<String, Object>> todos = contratosSismo();
        List<Map<String, Object>> elegidos = departamento == null || departamento.isBlank() ? todos
                : todos.stream().filter(c -> departamento.trim().equalsIgnoreCase((String) c.get("departamento"))).toList();
        BigDecimal valor = sumar(elegidos);
        BigDecimal directa = sumar(elegidos.stream()
                .filter(c -> String.valueOf(c.get("modalidad")).toLowerCase().contains("directa")).toList());
        Map<String, Object> resumen = new LinkedHashMap<>();
        resumen.put("contratos", elegidos.size());
        resumen.put("valor", valor);
        resumen.put("entidades", elegidos.stream().map(c -> c.get("nit_entidad")).filter(Objects::nonNull).distinct().count());
        resumen.put("fraccion_directa", valor.signum() == 0 ? null : directa.divide(valor, 4, RoundingMode.HALF_UP));
        resumen.put("sin_municipio", elegidos.stream().filter(c -> c.get("municipio") == null).count());
        resumen.put("mencionan_fondo_milagro",
                elegidos.stream().filter(c -> Boolean.TRUE.equals(c.get("menciona_fondo_milagro"))).count());

        Map<String, List<Map<String, Object>>> grupos = new LinkedHashMap<>();
        todos.forEach(c -> grupos.computeIfAbsent((String) c.get("departamento"), d -> new ArrayList<>()).add(c));
        List<Map<String, Object>> departamentos = new ArrayList<>();
        grupos.forEach((d, lista) -> departamentos.add(params("departamento", d, "contratos", lista.size(), "valor", sumar(lista))));
        departamentos.sort(Comparator.comparing((Map<String, Object> d) -> (BigDecimal) d.get("valor")).reversed());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("resumen", resumen);
        out.put("por_departamento", departamentos);
        out.put("contratos", elegidos.stream().skip(Math.max(0, offset)).limit(Math.clamp(limit, 1, MAX_LIMIT)).toList());
        out.put("corte", corte("fact_contrato", "fact_factura"));
        return out;
    }

    /**
     * Sincronizado: si llegan varios a la vez, uno consulta y los demás esperan su resultado. Lo usa también la
     * máquina del tiempo (ContrafactualService), así los dos comparten la misma lectura de 8 segundos.
     */
    public synchronized List<Map<String, Object>> contratosSismo() {
        if (sismo == null || sismoLeido.isBefore(Instant.now().minus(Duration.ofHours(1)))) {
            refrescarSismo();
        }
        return sismo;
    }

    /** Sin candado a propósito: mientras el precalentado lee, los demás siguen con lo que ya estaba en caché. */
    public void refrescarSismo() {
        sismo = db.list("SELECT * FROM mart.v_contratos_sismo ORDER BY valor DESC NULLS LAST, id_contrato", Map.of());
        sismoLeido = Instant.now();
    }

    private static BigDecimal sumar(List<Map<String, Object>> contratos) {
        return contratos.stream().map(c -> (BigDecimal) c.get("valor")).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Pagos de SECOP II que ya usaron un CUFE: la misma factura no se cobra dos veces, ni a dos entidades. */
    public Map<String, Object> cufe(String cufeCrudo) {
        String cufe = cufeCrudo == null ? "" : cufeCrudo.trim().toLowerCase();
        if (!cufe.matches("[0-9a-f]{96}")) {
            throw new IllegalArgumentException("el CUFE tiene 96 caracteres, entre números y letras de la a a la f");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("cufe", cufe);
        out.put("pagos", db.list("""
                SELECT id_contrato, entidad, numero_factura, fecha_emision, fecha_pago, valor_total, estado
                FROM core.fact_pago WHERE cufe = :cufe ORDER BY fecha_emision LIMIT 20""", Map.of("cufe", cufe)));
        out.put("corte", corte("fact_pago"));
        return out;
    }

    /** Precio de referencia de la Tienda Virtual: base de la alerta de sobreprecio (mediana + 30 %). */
    public List<Map<String, Object>> precios(String item, String unidad) {
        if (item == null || item.trim().length() < 3) {
            throw new IllegalArgumentException("escribí al menos 3 letras del ítem");
        }
        return db.list("""
                SELECT item, unidad, n, desde, hasta, p25, mediana, p75, round(CAST(mediana * 1.3 AS numeric), 0) AS umbral_sobreprecio
                FROM mart.precios_referencia
                WHERE item ILIKE :q AND (CAST(:u AS text) IS NULL OR unidad ILIKE CAST(:u AS text))
                ORDER BY n DESC LIMIT 20""",
                params("q", "%" + item.trim() + "%", "u", unidad == null || unidad.isBlank() ? null : unidad.trim()));
    }

    private List<Map<String, Object>> corte(String... tablas) {
        return db.list("SELECT tabla, fuente, fecha_corte FROM core.corte WHERE tabla IN (:t)",
                Map.of("t", List.of(tablas)));
    }

    /** Map.of no acepta nulos, y aquí un filtro vacío se pasa como null a propósito. */
    private static Map<String, Object> params(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }
}
