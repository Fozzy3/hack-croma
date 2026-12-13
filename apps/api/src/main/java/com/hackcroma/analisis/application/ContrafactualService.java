package com.hackcroma.analisis.application;

import com.hackcroma.analisis.AnalisisModule;
import com.hackcroma.analisis.infrastructure.persistence.AnalisisDb;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import org.springframework.stereotype.Service;

/**
 * Máquina del tiempo del sismo: corre los controles de la plataforma sobre los contratos reales de SECOP II firmados
 * desde el 10 de agosto de 2026 y cuenta cuáles habrían quedado retenidos para revisión antes del primer pago.
 *
 * <p>Solo se usan reglas que la app ya aplica (cada causa dice cuál) y que se pueden reconstruir con datos abiertos. Lo
 * que no se puede reconstruir va en {@link #NO_APLICADAS}. Devuelve hechos: que un contrato hubiera quedado retenido
 * no dice que haya algo irregular, dice que una persona lo habría revisado antes de pagar.
 *
 * <p>El universo sale de la misma lectura que /analisis/sismo (una vez por hora). Las señales se calculan en el
 * warehouse con una sola consulta, y el resultado se guarda una hora por cada fecha de corte.
 */
@Service
@AnalisisModule
public class ContrafactualService {

    /** Fecha del sismo: también es la fecha de inicio de la emergencia en la app (alerta fecha_anterior). */
    public static final LocalDate SISMO = LocalDate.of(2026, 8, 10);
    private static final Duration TTL = Duration.ofHours(1);
    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    private static final int TOP = 20;

    /** Una causa de retención: la columna booleana del SQL y el control de la app al que corresponde. */
    public record Causa(String clave, String nombre, String control, String etapa, String criterio) {
    }

    public static final List<Causa> CAUSAS = List.of(
            new Causa("precio_atipico", "Precio fuera de la banda de referencia",
                    "Sobreprecio (R6, CupoService): la asignación pasa a revisión",
                    "asignación",
                    "SECOP no trae precio unitario. Aproximación: el valor del contrato supera 10 veces la mediana de su "
                            + "código UNSPSC en el año (mart.v_precio_atipico, grupos de 20 contratos o más). En la app el "
                            + "umbral es la mediana de la Tienda Virtual más 30 % por ítem y unidad."),
            new Causa("empresa_reciente", "Proveedor recién creado",
                    "Proveedor atípico (R3, empresa_reciente): el proveedor queda en revisión",
                    "inscripción del proveedor",
                    "Matrícula mercantil más antigua del RUES con menos de seis meses al firmar el contrato."),
            new Causa("direccion_repetida", "Dirección compartida",
                    "Dirección repetida (R3, direccion_en_secop): el proveedor queda en revisión",
                    "inscripción del proveedor",
                    "Otras empresas, entre 1 y 19, registran la misma dirección (mart.v_direccion_repetida)."),
            new Causa("multas_secop", "Multas previas en SECOP",
                    "Antecedentes (R3, multas_secop): el proveedor queda en revisión",
                    "inscripción del proveedor",
                    "La empresa tenía una multa o sanción en firme en SECOP antes de la fecha de firma (core.fact_multa)."),
            new Causa("facturado_mayor_contrato", "Facturado mayor que el contrato",
                    "F2 (R5): la factura se bloquea",
                    "factura",
                    "Lo facturado hasta la fecha de corte supera el valor del contrato más sus adiciones registradas."),
            new Causa("cufe_duplicado", "CUFE repetido",
                    "F1 y «Ya cobrada en SECOP» (R5, R6): la factura se rechaza o el pago queda retenido",
                    "pago",
                    "Un CUFE del plan de pagos del contrato aparece en otro pago de SECOP II (mart.v_cufe_duplicado)."),
            new Causa("factura_duplicada", "Posible factura duplicada",
                    "Posible duplicada (R6): el pago queda retenido",
                    "pago",
                    "El mismo proveedor cobró el mismo número de factura por el mismo valor en otro contrato "
                            + "(mart.v_factura_duplicada)."),
            new Causa("factura_anterior", "Factura anterior al sismo",
                    "Factura anterior (R6, fecha_anterior): el pago queda retenido",
                    "pago",
                    "Una factura del contrato tiene fecha anterior al 10 de agosto de 2026."));

    /** Lo que la app controla o lo que se pidió medir, pero que no se puede reconstruir sobre contratos reales. */
    public static final List<Map<String, String>> NO_APLICADAS = List.of(
            Map.of("regla", "Oferente único",
                    "motivo", "La app no tiene un control de oferente único; contarlo sería inventar una regla."),
            Map.of("regla", "Contratación directa sin justificar (L2)",
                    "motivo", "Todos los contratos de SECOP II del sismo traen una justificación de la modalidad. SECOP no "
                            + "dice si existe el acto administrativo que exige L2, así que no se puede saber si faltaba."),
            Map.of("regla", "Adición mayor al 50 % (L4)",
                    "motivo", "Está en el marco legal pero la app todavía no la aplica."),
            Map.of("regla", "Sin contratos previos, sin beneficiarios finales, declarado distinto a lo verificado",
                    "motivo", "Dependen de lo que el proveedor declara al inscribirse, y eso no está en SECOP."),
            Map.of("regla", "Sobreprecio por ítem, cantidad imposible, otro actor compró lo mismo, colusión",
                    "motivo", "SECOP no publica precios unitarios, horas de máquina ni cotizaciones del contrato."),
            Map.of("regla", "DIAN y RADIAN (F6 a F9), Procuraduría, llamada al beneficiario, recibido (L6)",
                    "motivo", "Son consultas en vivo o pasos que solo existen dentro de la plataforma."));

    /**
     * Una fila por contrato con una columna booleana por causa (mismo nombre que {@link Causa#clave()}), lo facturado
     * y lo pagado hasta la fecha de corte. Los ids van escritos en el SQL (validados con {@link #ID}): con parámetros el plan genérico de Postgres no ve cuántos son, recorre
     * las tablas completas y pasa de los 15 s; con literales tarda menos de un segundo.
     */
    static final String SQL_SENALES = """
            WITH c AS MATERIALIZED (
              SELECT id_contrato, doc_proveedor, fecha_firma, valor, valor_adiciones
              FROM core.fact_contrato WHERE id_contrato IN (%1$s)
            ), fac AS (
              SELECT f.id_contrato, sum(f.valor_total) AS facturado,
                     bool_or(f.fecha_factura < DATE '%2$s') AS factura_anterior
              FROM core.fact_factura f JOIN c USING (id_contrato)
              WHERE f.fecha_factura IS NULL OR f.fecha_factura <= DATE '%3$s'
              GROUP BY 1
            ), pag AS (
              SELECT p.id_contrato,
                     sum(p.valor_total) FILTER (WHERE p.fecha_pago <= DATE '%3$s') AS pagado,
                     min(p.fecha_pago) FILTER (WHERE p.fecha_pago <= DATE '%3$s') AS primer_pago,
                     bool_or(p.cufe IN (SELECT cufe FROM mart.v_cufe_duplicado)) AS cufe_duplicado
              FROM core.fact_pago p JOIN c USING (id_contrato)
              WHERE p.fecha_emision IS NULL OR p.fecha_emision <= DATE '%3$s'
              GROUP BY 1
            ), dir AS MATERIALIZED (
              SELECT DISTINCT unnest(nits) AS nit FROM mart.v_direccion_repetida
            ), atip AS MATERIALIZED (
              SELECT DISTINCT a.id_contrato FROM mart.v_precio_atipico a JOIN c USING (id_contrato)
            ), fdup AS MATERIALIZED (
              SELECT DISTINCT unnest(ids_contrato) AS id_contrato FROM mart.v_factura_duplicada
            )
            SELECT c.id_contrato,
                   c.id_contrato IN (SELECT id_contrato FROM atip) AS precio_atipico,
                   coalesce(p.fecha_matricula > c.fecha_firma - INTERVAL '6 months', false) AS empresa_reciente,
                   coalesce(c.doc_proveedor IN (SELECT nit FROM dir), false) AS direccion_repetida,
                   EXISTS (SELECT 1 FROM core.fact_multa m
                           WHERE m.doc_proveedor = c.doc_proveedor AND m.fecha_firmeza <= c.fecha_firma) AS multas_secop,
                   coalesce(fac.facturado > c.valor + coalesce(c.valor_adiciones, 0), false) AS facturado_mayor_contrato,
                   coalesce(pag.cufe_duplicado, false) AS cufe_duplicado,
                   c.id_contrato IN (SELECT id_contrato FROM fdup) AS factura_duplicada,
                   coalesce(fac.factura_anterior, false) AS factura_anterior,
                   fac.facturado, pag.pagado, pag.primer_pago
            FROM c
            LEFT JOIN core.dim_proveedor p ON p.documento = c.doc_proveedor
            LEFT JOIN fac USING (id_contrato)
            LEFT JOIN pag USING (id_contrato)""";

    static final String METODOLOGIA = "Universo: contratos de SECOP II firmados entre el 10 de agosto de 2026 y la fecha "
            + "de corte que el filtro de docs/requerimientos.md §6 asocia al sismo (mart.v_contratos_sismo). A cada uno se "
            + "le aplican los controles de la plataforma que se pueden reconstruir con datos abiertos, con la información "
            + "disponible a la fecha de corte: facturas y pagos hasta esa fecha, y multas en firme antes de la firma. Un "
            + "contrato con al menos una causa habría quedado retenido para revisión antes del primer pago; una persona "
            + "decide si se libera. El monto retenido es el valor del contrato. «Ya pagado» es lo que el plan de pagos de "
            + "SECOP II marca como pagado hasta la fecha de corte: dinero que, con la plataforma, habría esperado la "
            + "revisión. La dirección, la matrícula y la banda de precios se leen como están hoy en el warehouse, no "
            + "como estaban el día de la firma. Ninguna causa afirma que haya fraude ni irregularidad.";

    private final AnalisisService analisis;
    private final AnalisisDb db;
    private final Map<LocalDate, Calculo> cache = new HashMap<>();

    private record Calculo(Map<String, Object> resultado, Instant en) {
    }

    public ContrafactualService(AnalisisService analisis, AnalisisDb db) {
        this.analisis = analisis;
        this.db = db;
    }

    /** Sin corte, hoy. Sincronizado: la consulta pesa y no vale la pena hacerla dos veces a la vez. */
    public synchronized Map<String, Object> calcular(String corteCrudo) {
        LocalDate corte = leerCorte(corteCrudo, LocalDate.now(BOGOTA));
        Calculo c = cache.get(corte);
        if (c == null || c.en().isBefore(Instant.now().minus(TTL))) {
            c = new Calculo(consultar(corte), Instant.now());
            cache.put(corte, c);
        }
        return c.resultado();
    }

    public static LocalDate leerCorte(String crudo, LocalDate hoy) {
        if (crudo == null || crudo.isBlank()) {
            return hoy;
        }
        LocalDate corte;
        try {
            corte = LocalDate.parse(crudo.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("la fecha de corte va como AAAA-MM-DD");
        }
        if (corte.isBefore(SISMO) || corte.isAfter(hoy)) {
            throw new IllegalArgumentException("la fecha de corte va del %s a hoy".formatted(SISMO));
        }
        return corte;
    }

    private Map<String, Object> consultar(LocalDate corte) {
        List<Map<String, Object>> base = analisis.contratosSismo().stream()
                .filter(c -> "SECOP II".equals(c.get("sistema")))
                .filter(c -> c.get("id_contrato") != null)
                .filter(c -> {
                    LocalDate firma = fecha(c.get("fecha_firma"));
                    return firma != null && !firma.isAfter(corte);
                })
                .toList();
        List<Map<String, Object>> senales = base.isEmpty() ? List.of()
                : db.list(SQL_SENALES.formatted(literales(base), SISMO, corte), Map.of());
        Map<String, Object> out = resumir(base, senales, corte);
        out.put("fuentes", db.list("SELECT tabla, fuente, fecha_corte FROM core.corte WHERE tabla IN (:t)",
                Map.of("t", List.of("fact_contrato", "fact_factura", "fact_pago", "fact_multa", "dim_proveedor"))));
        out.put("calculado_en", Instant.now().toString());
        return out;
    }

    /** El cálculo sin base de datos: qué causas tiene cada contrato y cuánto suman. Público para las pruebas. */
    public static Map<String, Object> resumir(List<Map<String, Object>> base, List<Map<String, Object>> senales,
                                              LocalDate corte) {
        Map<Object, Map<String, Object>> porId = new HashMap<>();
        for (Map<String, Object> s : senales) {
            // Si el warehouse trajera un id repetido, una causa en cualquiera de las filas cuenta.
            porId.merge(s.get("id_contrato"), s, (a, b) -> {
                Map<String, Object> m = new HashMap<>(a);
                CAUSAS.forEach(k -> m.put(k.clave(), si(a.get(k.clave())) || si(b.get(k.clave()))));
                return m;
            });
        }

        Map<String, Acumulado> causas = new LinkedHashMap<>();
        CAUSAS.forEach(k -> causas.put(k.clave(), new Acumulado()));
        Map<Integer, Acumulado> porNumero = new TreeMap<>();
        Acumulado universo = new Acumulado();
        Acumulado retenidos = new Acumulado();
        Acumulado varias = new Acumulado();
        List<Map<String, Object>> filas = new ArrayList<>();

        for (Map<String, Object> c : base) {
            Map<String, Object> s = porId.getOrDefault(c.get("id_contrato"), Map.of());
            BigDecimal valor = numero(c.get("valor"));
            BigDecimal facturado = numero(s.get("facturado"));
            BigDecimal pagado = numero(s.get("pagado"));
            universo.sumar(valor, facturado, pagado);
            List<String> suyas = CAUSAS.stream().map(Causa::clave).filter(k -> si(s.get(k))).toList();
            if (suyas.isEmpty()) {
                continue;
            }
            retenidos.sumar(valor, facturado, pagado);
            porNumero.computeIfAbsent(suyas.size(), n -> new Acumulado()).sumar(valor, facturado, pagado);
            if (suyas.size() >= 2) {
                varias.sumar(valor, facturado, pagado);
            }
            for (String k : suyas) {
                Acumulado a = causas.get(k);
                a.sumar(valor, facturado, pagado);
                if (suyas.size() == 1) {
                    a.soloEsta++;
                }
            }
            Map<String, Object> fila = new LinkedHashMap<>();
            fila.put("id_contrato", c.get("id_contrato"));
            fila.put("entidad", c.get("entidad"));
            fila.put("departamento", c.get("departamento"));
            fila.put("municipio", c.get("municipio"));
            fila.put("fecha_firma", c.get("fecha_firma"));
            fila.put("valor", pesos(valor));
            fila.put("facturado", pesos(facturado));
            fila.put("pagado", pesos(pagado));
            fila.put("primer_pago", s.get("primer_pago"));
            fila.put("url", c.get("url"));
            fila.put("causas", suyas);
            filas.add(fila);
        }
        filas.sort(Comparator.comparing((Map<String, Object> f) -> (BigDecimal) f.get("valor")).reversed()
                .thenComparing(f -> String.valueOf(f.get("id_contrato"))));

        List<Map<String, Object>> porCausa = new ArrayList<>();
        for (Causa k : CAUSAS) {
            Acumulado a = causas.get(k.clave());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("causa", k.clave());
            m.put("nombre", k.nombre());
            m.put("control", k.control());
            m.put("etapa", k.etapa());
            m.put("criterio", k.criterio());
            m.putAll(a.json());
            m.put("solo_esta_causa", a.soloEsta);
            porCausa.add(m);
        }
        List<Map<String, Object>> numero = new ArrayList<>();
        porNumero.forEach((n, a) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("causas", n);
            m.putAll(a.json());
            numero.add(m);
        });

        Map<String, Object> ret = new LinkedHashMap<>(retenidos.json());
        ret.put("fraccion_contratos", fraccion(BigDecimal.valueOf(retenidos.contratos), BigDecimal.valueOf(universo.contratos)));
        ret.put("fraccion_valor", fraccion(retenidos.valor, universo.valor));
        ret.put("con_dos_o_mas_causas", varias.json());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("corte", corte.toString());
        out.put("desde", SISMO.toString());
        out.put("universo", universo.json());
        out.put("retenidos", ret);
        out.put("por_causa", porCausa);
        out.put("por_numero_de_causas", numero);
        out.put("contratos", filas.stream().limit(TOP).toList());
        out.put("no_aplicadas", NO_APLICADAS);
        out.put("metodologia", METODOLOGIA);
        return out;
    }

    private static final class Acumulado {
        int contratos;
        int soloEsta;
        BigDecimal valor = BigDecimal.ZERO;
        BigDecimal facturado = BigDecimal.ZERO;
        BigDecimal pagado = BigDecimal.ZERO;
        int conPagos;

        void sumar(BigDecimal v, BigDecimal f, BigDecimal p) {
            contratos++;
            valor = valor.add(v);
            facturado = facturado.add(f);
            pagado = pagado.add(p);
            if (p.signum() > 0) {
                conPagos++;
            }
        }

        Map<String, Object> json() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("contratos", contratos);
            m.put("valor", pesos(valor));
            m.put("facturado", pesos(facturado));
            m.put("pagado", pesos(pagado));
            m.put("contratos_con_pagos", conPagos);
            return m;
        }
    }

    private static boolean si(Object b) {
        return Boolean.TRUE.equals(b);
    }

    /** El driver entrega numeric como BigDecimal y double precision como Double: se normaliza. Nulo es cero. */
    static BigDecimal numero(Object n) {
        if (n instanceof BigDecimal b) {
            return b;
        }
        return n instanceof Number x ? new BigDecimal(x.toString()) : BigDecimal.ZERO;
    }

    /** Pesos enteros, como el resto de la app. */
    private static BigDecimal pesos(BigDecimal v) {
        return v.setScale(0, RoundingMode.HALF_UP);
    }

    private static BigDecimal fraccion(BigDecimal parte, BigDecimal total) {
        return total.signum() == 0 ? null : parte.divide(total, 4, RoundingMode.HALF_UP);
    }

    /** Las fechas llegan como ISO (AnalisisDb.limpiar): "2026-08-11" o un instante "2026-08-11T05:00:00Z". */
    static LocalDate fecha(Object iso) {
        if (iso == null) {
            return null;
        }
        String s = Objects.toString(iso);
        return s.length() < 10 ? null : LocalDate.parse(s.substring(0, 10));
    }

    /** Formato de un id de contrato de SECOP: solo esto se escribe dentro del SQL. */
    static final java.util.regex.Pattern ID = java.util.regex.Pattern.compile("[A-Za-z0-9._-]{1,64}");

    static String literales(List<Map<String, Object>> base) {
        return base.stream().map(c -> String.valueOf(c.get("id_contrato"))).distinct()
                .filter(id -> ID.matcher(id).matches())
                .map(id -> "'" + id + "'")
                .collect(java.util.stream.Collectors.joining(","));
    }
}
