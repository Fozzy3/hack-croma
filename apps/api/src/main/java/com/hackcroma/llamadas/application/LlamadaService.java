package com.hackcroma.llamadas.application;

import com.hackcroma.facturas.application.FacturaService;
import com.hackcroma.facturas.domain.Factura;
import com.hackcroma.llamadas.domain.Cotejo;
import com.hackcroma.llamadas.domain.Llamada;
import com.hackcroma.llamadas.domain.Muestreo;
import com.hackcroma.llamadas.domain.PesoRiesgo;
import com.hackcroma.llamadas.domain.TelefonoSeudonimo;
import com.hackcroma.radar.domain.TokenQr;
import com.hackcroma.reputacion.application.ReputacionService;
import com.hackcroma.shared.Huella;
import com.hackcroma.shared.Movimientos;
import com.hackcroma.shared.Parecido;
import com.hackcroma.shared.modo.ModoDatos;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Antes de pagar se le pregunta a quien debía recibir. No «¿recibió?», que se contesta con un sí, sino un hecho
 * que se compara con la factura: cuántos llegaron y, si la línea lo trae, un atributo que se ve (marca, color,
 * tamaño, presentación). Lo esperado no se le dice a quien contesta; el {@link Cotejo} decide después.
 *
 * Además, si el mismo teléfono es el contacto de varias familias, alerta (posibles beneficiarios fantasma):
 * se compara el HMAC del número, que no se guarda.
 *
 * Con datos reales no hay respuestas simuladas: suena una sola llamada, por toda la factura, y la contesta una persona.
 *
 * ponytail: cuatro respuestas simuladas y una en vivo, para la demo; la factura se reparte por igual entre las
 * cinco familias. Con la lista real de la entidad, cada familia con lo que le tocaba y su teléfono, todas en
 * vivo, elegidas por el sorteo y con un mínimo de respuestas.
 */
@Service
public class LlamadaService {

    private static final int SIMULADAS = 4;
    /** Unidades que no dicen nada de cómo se ve lo entregado: con ellas se pregunta solo la cantidad. */
    private static final Set<String> SIN_ATRIBUTO = Set.of("unidad", "unidades", "und", "un", "contrato", "servicio",
            "global", "item", "dia", "dias", "hora", "horas", "mes");
    /** Desde estos puntos de riesgo (sin contar el monto), la simulación muestra discrepancias (ver docs/llamada.md). */
    private static final int SENALES_DISCREPANCIAS = 2;
    private static final String DESARROLLO = "solo-para-desarrollo-cambiar";

    /** Las respuestas posibles y, si frenan el pago, lo que verá el supervisor. */
    private static final Map<String, String> RESPUESTAS = Map.of("si", "", "no_sabe", "",
            "no", "Un beneficiario dice que no recibió.",
            "incompleto", "Un beneficiario dice que recibió menos de lo acordado.");

    private final JdbcTemplate jdbc;
    private final Movimientos movimientos;
    private final FacturaService facturas;
    private final SorteoService sorteos;
    private final String agente;
    private final int tolerancia;
    private final TelefonoSeudonimo telefonos;
    private final int umbralFamilias;
    /** Cero con datos reales: no se inventa lo que dijo una familia. */
    private final int simuladas;

    /** Cada respuesta mueve la reputación del proveedor (y su cupo). */
    @org.springframework.beans.factory.annotation.Autowired
    private ReputacionService reputacion;

    public LlamadaService(JdbcTemplate jdbc, Movimientos movimientos, FacturaService facturas, SorteoService sorteos,
                          @Value("${llamadas.elevenlabs:false}") boolean elevenlabs,
                          @Value("${llamadas.agente:}") String agente,
                          @Value("${llamadas.verifica.tolerancia:10}") int tolerancia,
                          @Value("${llamadas.telefono.sal:solo-para-desarrollo-cambiar}") String sal,
                          @Value("${llamadas.telefono.umbral-familias:3}") int umbralFamilias,
                          ModoDatos modo) {
        this.jdbc = jdbc;
        this.movimientos = movimientos;
        this.facturas = facturas;
        this.sorteos = sorteos;
        this.agente = elevenlabs ? agente : "";
        if (tolerancia < 0 || tolerancia > 100 || umbralFamilias < 2) {
            throw new IllegalArgumentException("la tolerancia va de 0 a 100 y el umbral de familias es al menos 2");
        }
        this.tolerancia = tolerancia;
        if (sal == null || sal.isBlank()) {
            // Un .env copiado de env.example la trae vacía: la API arranca igual, con aviso.
            LoggerFactory.getLogger(getClass()).warn("LLAMADAS_SAL_TELEFONO vacía: se usa la llave de desarrollo");
            sal = DESARROLLO;
        }
        this.telefonos = new TelefonoSeudonimo(sal);
        this.umbralFamilias = umbralFamilias;
        this.simuladas = modo.real() ? 0 : SIMULADAS;
    }

    /** Lo que dice la factura sobre el atributo, si el supervisor lo indica al llamar. */
    public record Atributo(String tipo, String valor) {
    }

    @Transactional
    public void lanzar(long facturaId, String rol) {
        lanzar(facturaId, null, rol);
    }

    /**
     * `atributo` es opcional (p. ej. marca «Cristal»). Sin él se usa la unidad de la factura si dice cómo se
     * ve lo entregado («bolsa de 6 litros»); si no, se pregunta solo la cantidad.
     */
    @Transactional
    public void lanzar(long facturaId, Atributo atributo, String rol) {
        movimientos.bloquear();
        Factura f = facturas.buscar(facturaId);
        if (!f.estado().equals("registrada") || f.recibida() < f.cantidad() || f.nivel().equals("rojo")) {
            throw new IllegalArgumentException("se llama cuando la factura ya tiene el recibido completo y no tiene alertas");
        }
        if (jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM llamada WHERE factura_id = ?)", Boolean.class, facturaId)) {
            throw new IllegalArgumentException("ya se llamó a los beneficiarios de esta factura");
        }
        Map<String, Object> linea = jdbc.queryForMap("""
                SELECT a.item, a.unidad FROM factura f JOIN asignacion a ON a.id = f.asignacion_id WHERE f.id = ?""", facturaId);
        String item = (String) linea.get("item");
        String unidad = (String) linea.get("unidad");
        Cotejo.Esperado esperado = esperado(f.cantidad(), unidad, atributo);
        // Solo la simulación: una entrega con señales de riesgo trae respuestas que no cuadran, para ver las alertas.
        // El monto solo no cuenta: una compra grande y limpia debe cuadrar.
        Muestreo.Entrega riesgo = sorteos.riesgo(facturaId);
        boolean discrepancias = riesgo.peso() - 1 - (riesgo.riesgos().contains(PesoRiesgo.MONTO) ? 1 : 0) >= SENALES_DISCREPANCIAS;

        for (int i = 1; i <= simuladas; i++) {
            long cantidad = discrepancias && i == 3 ? esperado.cantidad() / 2 : esperado.cantidad();
            String dicho = discrepancias && i == 4 && esperado.conAtributo() ? "otra" : esperado.atributo();
            String telefono = discrepancias && i >= 2 ? "+573009%06d".formatted(facturaId % 1_000_000)
                    : "+57301%d%06d".formatted(i, facturaId % 1_000_000);   // ficticios: solo se guarda su HMAC
            long id = insertar(facturaId, true, i, esperado, telefonos.huella(telefono), rol);
            registrar(id, new Llamada.Reporte(null, cantidad, dicho));
        }
        insertar(facturaId, false, simuladas + 1, esperado, null, rol);
        movimientos.sellar(rol, "llamadas a beneficiarios | factura #%d | %d simuladas y 1 en vivo | se pregunta %s"
                .formatted(facturaId, simuladas, esperado.conAtributo() ? "cantidad y " + esperado.atributoTipo() : "cantidad"));
        jdbc.queryForList("SELECT DISTINCT telefono_hmac FROM llamada WHERE factura_id = ? AND telefono_hmac IS NOT NULL",
                String.class, facturaId).forEach(h -> revisarTelefono(h, facturaId, rol));
    }

    /** Lo que le toca a cada familia de la ronda. */
    private Cotejo.Esperado esperado(long cantidad, String unidad, Atributo atributo) {
        long porFamilia = Math.max(1, (cantidad + simuladas) / (simuladas + 1));
        if (atributo != null && atributo.valor() != null && !atributo.valor().isBlank()) {
            String tipo = atributo.tipo() == null || atributo.tipo().isBlank() ? "marca" : Movimientos.texto(atributo.tipo(), "el tipo de atributo");
            return new Cotejo.Esperado(porFamilia, tipo, Movimientos.texto(atributo.valor(), "el atributo"));
        }
        boolean dice = unidad != null && !SIN_ATRIBUTO.contains(Parecido.limpiar(unidad));
        return new Cotejo.Esperado(porFamilia, dice ? "presentación" : null, dice ? unidad : null);
    }

    private long insertar(long facturaId, boolean simulada, int n, Cotejo.Esperado e, String telefonoHmac, String rol) {
        return jdbc.queryForObject("""
                INSERT INTO llamada (factura_id, simulada, rol, familia, cantidad_esperada, atributo_tipo, atributo_esperado,
                                     telefono_hmac)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""", Long.class, facturaId, simulada, rol,
                "F%d-%d".formatted(facturaId, n), e.cantidad(), e.atributoTipo(), e.atributo(), telefonoHmac);
    }

    @Transactional
    public void responder(long id, String respuesta) {
        responder(id, new Llamada.Reporte(respuesta, null, null));
    }

    /** Si no recibió o recibió menos, el pase de un solo uso para abrir su caso (docs/ciudadania.md). */
    @Transactional
    public Optional<String> responder(long id, Llamada.Reporte r) {
        movimientos.bloquear();
        registrar(id, r);
        String pase = TokenQr.azar();
        int dados = jdbc.update("UPDATE llamada SET pase_sha256 = ? WHERE id = ? AND respuesta IN ('no', 'incompleto')",
                Huella.sha256(pase), id);
        return dados == 1 ? Optional.of(pase) : Optional.empty();
    }

    /**
     * Con cantidad, el {@link Cotejo} decide la respuesta y el veredicto; sin ella (botones de antes), la respuesta
     * es la que dijo. Lo que no cuadra abre una alerta y frena el pago hasta que decida el supervisor.
     */
    private void registrar(long id, Llamada.Reporte r) {
        if (r == null || r.cantidad() == null && (r.respuesta() == null || !RESPUESTAS.containsKey(r.respuesta()))) {
            throw new IllegalArgumentException("la respuesta debe ser si, no, incompleto o no_sabe, o traer la cantidad");
        }
        if (r.cantidad() != null && (r.cantidad() < 0 || r.cantidad() > Movimientos.VALOR_MAXIMO)) {
            throw new IllegalArgumentException("la cantidad reportada no puede ser negativa");
        }
        String atributo = r.atributo() == null || r.atributo().isBlank() ? null : Movimientos.texto(r.atributo(), "el atributo");
        Map<String, Object> l = jdbc.queryForList("""
                SELECT l.factura_id, l.rol, l.familia, l.cantidad_esperada, l.atributo_tipo, l.atributo_esperado, a.item
                FROM llamada l JOIN factura f ON f.id = l.factura_id JOIN asignacion a ON a.id = f.asignacion_id
                WHERE l.id = ? AND l.respuesta IS NULL FOR UPDATE OF l""", id).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("esa llamada no existe o ya tiene respuesta"));
        long factura = (Long) l.get("factura_id");
        String rol = (String) l.get("rol");
        String familia = l.get("familia") == null ? "#" + id : (String) l.get("familia");
        Long esperada = (Long) l.get("cantidad_esperada");

        String respuesta = r.respuesta();
        Cotejo.Resultado cotejo = null;
        if (r.cantidad() != null && esperada != null) {
            cotejo = Cotejo.comparar(new Cotejo.Esperado(esperada, (String) l.get("atributo_tipo"),
                    (String) l.get("atributo_esperado")), r.cantidad(), atributo, tolerancia);
            respuesta = cotejo.respuesta();
        } else if (r.cantidad() != null) {
            respuesta = r.cantidad() == 0 ? "no" : "si";   // llamada anterior a V13: no hay con qué comparar
        }
        jdbc.update("""
                UPDATE llamada SET respuesta = ?, respondida_en = now(), cantidad_reportada = ?, atributo_reportado = ?,
                       veredicto = ? WHERE id = ?""", respuesta, r.cantidad(), atributo, cotejo == null ? null : cotejo.veredicto(), id);
        movimientos.sellar(rol, "llamada #%d | factura #%d | respuesta %s%s".formatted(id, factura, respuesta,
                cotejo == null ? "" : " | reportó %d de %d | %s".formatted(r.cantidad(), esperada, cotejo.veredicto())));
        reputacion.alResponder(id, rol);

        String item = (String) l.get("item");
        if (cotejo == null) {
            if (!RESPUESTAS.get(respuesta).isEmpty()) {
                movimientos.alertar("factura", factura, "beneficiario_no_recibio", RESPUESTAS.get(respuesta), rol);
            }
            return;
        }
        switch (cotejo.veredicto()) {
            case "no_recibio" -> movimientos.alertar("factura", factura, "beneficiario_no_recibio",
                    "La familia %s dice que no le llegó «%s»; la factura cuenta %d para ella.".formatted(familia, item, esperada), rol);
            case "entrega_incompleta" -> movimientos.alertar("factura", factura, "entrega_incompleta",
                    "La familia %s reporta %d de %d «%s»: faltan %d (tolerancia %d %%).".formatted(familia, r.cantidad(),
                            esperada, item, cotejo.faltan(), tolerancia), rol);
            case "atributo_distinto" -> movimientos.alertar("factura", factura, "atributo_distinto",
                    "La familia %s dice que la %s de «%s» era «%s»; la factura dice «%s».".formatted(familia,
                            l.get("atributo_tipo"), item, atributo, l.get("atributo_esperado")), rol);
            default -> { }
        }
    }

    /**
     * El mismo teléfono como contacto de `umbralFamilias` o más familias: alerta en la factura, una sola vez por
     * teléfono. La evidencia lleva el comienzo de la huella, no el número.
     */
    private void revisarTelefono(String huella, long factura, String rol) {
        Map<String, Object> c = jdbc.queryForMap("""
                SELECT count(DISTINCT COALESCE(familia, '#' || id)) AS familias,
                       string_agg(DISTINCT COALESCE(familia, '#' || id), ', ') AS cuales,
                       string_agg(DISTINCT factura_id::text, ', #') AS facturas
                FROM llamada WHERE telefono_hmac = ?""", huella);
        long familias = (Long) c.get("familias");
        String corta = huella.substring(0, 12);
        if (familias < umbralFamilias || jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM alerta WHERE tipo = 'telefono_compartido' AND factura_id = ? AND evidencia LIKE ?)""",
                Boolean.class, factura, "%" + corta + "%")) {
            return;
        }
        movimientos.alertar("factura", factura, "telefono_compartido",
                "El mismo teléfono (huella %s…) es el contacto de %d familias: %s (factura #%s). Puede haber beneficiarios repetidos o inexistentes."
                        .formatted(corta, familias, c.get("cuales"), c.get("facturas")), rol);
    }

    /** La salida cuando nadie contesta: no se aprueba ni se rechaza sola, la decide el supervisor. */
    @Transactional
    public void cerrar(long facturaId, String rol) {
        movimientos.bloquear();
        int sinContestar = jdbc.update("""
                UPDATE llamada SET respuesta = 'no_contesta', respondida_en = now() WHERE factura_id = ? AND respuesta IS NULL
                """, facturaId);
        if (sinContestar == 0) {
            throw new IllegalArgumentException("no hay llamadas sin contestar en esa factura");
        }
        movimientos.sellar(rol, "llamadas cerradas | factura #%d | %d sin contestar".formatted(facturaId, sinContestar));
        movimientos.alertar("factura", facturaId, "sin_respuesta",
                "%d beneficiario(s) no contestaron; no se confirmó la entrega.".formatted(sinContestar), rol);
    }

    /** Lo esperado sale solo de las ya contestadas. */
    public List<Llamada> listar() {
        return jdbc.query("""
                SELECT l.*, a.item, a.unidad,
                       (SELECT count(DISTINCT COALESCE(o.familia, '#' || o.id)) FROM llamada o
                        WHERE o.telefono_hmac = l.telefono_hmac) AS mismo_telefono
                FROM llamada l JOIN factura f ON f.id = l.factura_id JOIN asignacion a ON a.id = f.asignacion_id
                ORDER BY l.id DESC LIMIT 500""", (rs, n) -> {
                    boolean contestada = rs.getString("respuesta") != null;
                    return new Llamada(rs.getLong("id"), rs.getLong("factura_id"), rs.getBoolean("simulada"),
                            rs.getString("respuesta"), rs.getString("familia"),
                            pregunta(rs.getString("item"), rs.getString("unidad"), rs.getString("atributo_tipo")),
                            contestada ? (Long) rs.getObject("cantidad_esperada") : null, (Long) rs.getObject("cantidad_reportada"),
                            rs.getString("atributo_tipo"), contestada ? rs.getString("atributo_esperado") : null,
                            rs.getString("atributo_reportado"), rs.getString("veredicto"), rs.getInt("mismo_telefono"),
                            rs.getObject("pidio_persona_en") != null);
                });
    }

    /** La más antigua sin contestar: el celular de la demo pregunta por ella hasta que suena. Sin lo esperado. */
    public Optional<Llamada.Entrante> entrante() {
        return entrante(null);
    }

    /** La de una factura; con null, la más antigua de todas. */
    public Optional<Llamada.Entrante> entrante(Long factura) {
        return jdbc.query("""
                SELECT l.id, l.atributo_tipo, a.item, a.municipio, a.unidad FROM llamada l
                JOIN factura f ON f.id = l.factura_id JOIN asignacion a ON a.id = f.asignacion_id
                WHERE l.respuesta IS NULL AND l.factura_id = COALESCE(?::bigint, l.factura_id) ORDER BY l.id LIMIT 1
                """, (rs, n) -> new Llamada.Entrante(rs.getLong("id"), rs.getString("item"), rs.getString("municipio"), agente,
                        pregunta(rs.getString("item"), rs.getString("unidad"), rs.getString("atributo_tipo")),
                        unidadDicha(rs.getString("unidad")), rs.getString("atributo_tipo")), factura)
                .stream().findFirst();
    }

    /** La pregunta, tal cual se hace. No lleva cantidades ni el valor del atributo. */
    public static String pregunta(String item, String unidad, String atributoTipo) {
        String dicha = unidadDicha(unidad);
        String cantidad = dicha.equals("unidades") ? "¿Cuántas unidades de «%s» llegaron a su hogar?".formatted(item)
                : "¿Qué cantidad de «%s» llegó a su hogar, en %s?".formatted(item, dicha);
        return atributoTipo == null ? cantidad : cantidad + " ¿Y de qué %s eran?".formatted(atributoTipo);
    }

    /** «unidad» se dice «unidades»; lo demás tal cual («bolsas de 6 litros» ya viene en plural o se entiende). */
    static String unidadDicha(String unidad) {
        return unidad == null || SIN_ATRIBUTO.contains(Parecido.limpiar(unidad)) ? "unidades" : unidad;
    }
}
