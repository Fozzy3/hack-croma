package com.hackcroma.llamadas.application;

import com.hackcroma.facturas.application.FacturaService;
import com.hackcroma.facturas.domain.Factura;
import com.hackcroma.llamadas.domain.Llamada;
import com.hackcroma.shared.Movimientos;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Antes de pagar se le pregunta a quien debía recibir. El agente de voz pregunta y
 * anota; aquí una regla decide si el pago sigue o si lo mira el revisor.
 *
 * ponytail: cuatro respuestas simuladas y una en vivo, para la demo. Con la lista real de
 * la entidad, todas en vivo, elegidas al azar y con un mínimo de respuestas.
 */
@Service
public class LlamadaService {

    private static final int SIMULADAS = 4;

    /** Las respuestas posibles y, si frenan el pago, lo que verá el revisor. */
    private static final Map<String, String> RESPUESTAS = Map.of("si", "", "no_sabe", "",
            "no", "Un beneficiario dice que no recibió.",
            "incompleto", "Un beneficiario dice que recibió menos de lo acordado.");

    private final JdbcTemplate jdbc;
    private final Movimientos movimientos;
    private final FacturaService facturas;
    private final String agente;

    public LlamadaService(JdbcTemplate jdbc, Movimientos movimientos, FacturaService facturas,
                          @Value("${llamadas.elevenlabs:false}") boolean elevenlabs,
                          @Value("${llamadas.agente:}") String agente) {
        this.jdbc = jdbc;
        this.movimientos = movimientos;
        this.facturas = facturas;
        this.agente = elevenlabs ? agente : "";
    }

    @Transactional
    public void lanzar(long facturaId, String rol) {
        movimientos.bloquear();
        Factura f = facturas.buscar(facturaId);
        if (!f.estado().equals("registrada") || f.recibida() < f.cantidad() || f.nivel().equals("rojo")) {
            throw new IllegalArgumentException("se llama cuando la factura ya tiene el recibido completo y no tiene alertas");
        }
        if (jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM llamada WHERE factura_id = ?)", Boolean.class, facturaId)) {
            throw new IllegalArgumentException("ya se llamó a los beneficiarios de esta factura");
        }
        jdbc.update("""
                INSERT INTO llamada (factura_id, simulada, respuesta, rol, respondida_en)
                SELECT ?, true, 'si', ?, now() FROM generate_series(1, ?)
                """, facturaId, rol, SIMULADAS);
        jdbc.update("INSERT INTO llamada (factura_id, simulada, rol) VALUES (?, false, ?)", facturaId, rol);
        movimientos.sellar(rol, "llamadas a beneficiarios | factura #%d | %d simuladas y 1 en vivo".formatted(facturaId, SIMULADAS));
    }

    @Transactional
    public void responder(long id, String respuesta) {
        if (respuesta == null || !RESPUESTAS.containsKey(respuesta)) {
            throw new IllegalArgumentException("la respuesta debe ser si, no, incompleto o no_sabe");
        }
        movimientos.bloquear();
        Map<String, Object> llamada = jdbc.queryForList("""
                UPDATE llamada SET respuesta = ?, respondida_en = now() WHERE id = ? AND respuesta IS NULL
                RETURNING factura_id, rol
                """, respuesta, id).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("esa llamada no existe o ya tiene respuesta"));
        long factura = (Long) llamada.get("factura_id");
        String rol = (String) llamada.get("rol");
        movimientos.sellar(rol, "llamada #%d | factura #%d | respuesta %s".formatted(id, factura, respuesta));
        if (!RESPUESTAS.get(respuesta).isEmpty()) {
            movimientos.alertar("factura", factura, "beneficiario_no_recibio", RESPUESTAS.get(respuesta), rol);
        }
    }

    /** La salida cuando nadie contesta: no se aprueba ni se rechaza sola, la decide el revisor. */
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

    public List<Llamada> listar() {
        return jdbc.query("SELECT * FROM llamada ORDER BY id DESC LIMIT 500", (rs, n) -> new Llamada(rs.getLong("id"),
                rs.getLong("factura_id"), rs.getBoolean("simulada"), rs.getString("respuesta")));
    }

    /** La más antigua sin contestar: el celular de la demo pregunta por ella hasta que suena. */
    public Optional<Llamada.Entrante> entrante() {
        return jdbc.query("""
                SELECT l.id, a.item, a.municipio FROM llamada l
                JOIN factura f ON f.id = l.factura_id JOIN asignacion a ON a.id = f.asignacion_id
                WHERE l.respuesta IS NULL ORDER BY l.id LIMIT 1
                """, (rs, n) -> new Llamada.Entrante(rs.getLong("id"), rs.getString("item"), rs.getString("municipio"), agente))
                .stream().findFirst();
    }
}
