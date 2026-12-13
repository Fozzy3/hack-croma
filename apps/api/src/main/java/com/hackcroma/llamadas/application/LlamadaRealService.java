package com.hackcroma.llamadas.application;

import com.hackcroma.llamadas.domain.Llamada;
import com.hackcroma.llamadas.domain.LlamadaReal;
import com.hackcroma.llamadas.domain.Muestreo;
import com.hackcroma.llamadas.domain.Telefonia;
import com.hackcroma.shared.Movimientos;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * La llamada de verdad: marca el proveedor de voz y la respuesta llega desde su servidor (consulta o
 * webhook firmado), no desde el navegador. A la cadena va el hash de la transcripción, la respuesta, la
 * hora y la duración; del teléfono solo los dos últimos dígitos (docs/legal.md: nada personal en bloques).
 *
 * Si contesta una llamada en vivo de la ronda (`llamadaId`), la respuesta clara o la cantidad que dijo la persona
 * la registra {@link LlamadaService#responder}, que la compara con la factura y abre las alertas. Sin ninguna de
 * las dos sigue pendiente y decide el revisor. Al agente le llegan la pregunta, la unidad y el tipo de atributo,
 * nunca la cantidad ni el atributo esperados. Del teléfono, en la ronda, queda su HMAC para ver si lo comparten
 * varias familias.
 */
@Service
public class LlamadaRealService {

    private static final Pattern E164 = Pattern.compile("\\+[1-9][0-9]{7,14}");
    private static final Set<String> CLARAS = Set.of("si", "no", "incompleto", "no_sabe");
    /** Valor de la variable `atributo` cuando la factura no trae ninguno: el agente pregunta solo la cantidad. */
    static final String SIN_ATRIBUTO = "ninguno";

    private final JdbcTemplate jdbc;
    private final Movimientos movimientos;
    private final LlamadaService llamadas;
    private final Telefonia telefonia;
    private final TransactionTemplate tx;

    public LlamadaRealService(JdbcTemplate jdbc, Movimientos movimientos, LlamadaService llamadas, Telefonia telefonia,
                              TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.movimientos = movimientos;
        this.llamadas = llamadas;
        this.telefonia = telefonia;
        this.tx = tx;
    }

    public boolean activa() {
        return telefonia.activa();
    }

    /** Marca fuera de la transacción: no se tiene el candado de la emergencia mientras responde ElevenLabs. */
    public LlamadaReal llamar(String telefono, Long llamadaId, String nombre, String rol) {
        String numero = telefono == null ? "" : telefono.replaceAll("[\\s()-]", "");
        if (!E164.matcher(numero).matches()) {
            throw new IllegalArgumentException("el teléfono va con indicativo, por ejemplo +573001234567");
        }
        String quien = nombre == null || nombre.isBlank() ? "la persona beneficiaria" : Movimientos.texto(nombre, "nombre");
        Map<String, String> variables = Map.of("nombre", quien, "item", "la ayuda humanitaria", "municipio", "su municipio",
                "unidad", "unidades", "atributo", SIN_ATRIBUTO);
        if (llamadaId != null) {
            variables = jdbc.query("""
                    SELECT a.item, a.municipio, a.unidad, l.atributo_tipo FROM llamada l
                    JOIN factura f ON f.id = l.factura_id JOIN asignacion a ON a.id = f.asignacion_id
                    WHERE l.id = ? AND NOT l.simulada AND l.respuesta IS NULL
                      AND NOT EXISTS (SELECT 1 FROM llamada_real r WHERE r.llamada_id = l.id AND r.estado = 'en_curso')
                    """, (rs, n) -> Map.of("nombre", quien, "item", rs.getString("item"), "municipio", rs.getString("municipio"),
                            "unidad", LlamadaService.unidadDicha(rs.getString("unidad")),
                            "atributo", rs.getString("atributo_tipo") == null ? SIN_ATRIBUTO : rs.getString("atributo_tipo")),
                    llamadaId).stream().findFirst().orElseThrow(() -> new IllegalArgumentException(
                    "esa llamada no existe, es simulada, ya tiene respuesta o ya está sonando"));
        }
        if (!rolValido(rol)) {
            throw new IllegalArgumentException("el rol debe ser coordinador, actor o revisor");
        }
        Telefonia.Inicio inicio = telefonia.llamar(numero, variables);
        String fin = numero.substring(numero.length() - 2);
        long id = tx.execute(estado -> {
            movimientos.bloquear();
            long nueva = jdbc.queryForObject("""
                    INSERT INTO llamada_real (llamada_id, conversacion, telefono_final, rol) VALUES (?, ?, ?, ?) RETURNING id
                    """, Long.class, llamadaId, inicio.conversacion(), fin, rol);
            if (llamadaId != null) {
                llamadas.registrarTelefono(llamadaId, numero, rol);
            }
            movimientos.sellar(rol, "llamada real #%d iniciada | teléfono termina en %s | conversación %s%s"
                    .formatted(nueva, fin, inicio.conversacion(), llamadaId == null ? "" : " | llamada #" + llamadaId));
            return nueva;
        });
        return buscar(id);
    }

    /** Si sigue en curso, le pregunta al proveedor: así funciona aunque el webhook no llegue. */
    public LlamadaReal consultar(long id) {
        LlamadaReal r = buscar(id);
        if (r.estado().equals("en_curso") && telefonia.activa()) {
            Telefonia.Resultado resultado = telefonia.consultar(r.conversacion());
            if (!resultado.estado().equals("en_curso")) {
                cerrar(r.conversacion(), resultado);
                return buscar(id);
            }
        }
        return r;
    }

    /** False si la firma no cuadra. Un aviso de una conversación que no es nuestra se ignora. */
    public boolean avisar(String cuerpo, String firma) {
        Optional<Telefonia.Aviso> aviso = telefonia.aviso(cuerpo, firma);
        aviso.filter(a -> a.resultado() != null && !a.resultado().estado().equals("en_curso"))
                .ifPresent(a -> cerrar(a.conversacion(), a.resultado()));
        return aviso.isPresent();
    }

    /** Idempotente: el webhook y la consulta pueden llegar a la vez y solo uno sella. */
    void cerrar(String conversacion, Telefonia.Resultado r) {
        String transcripcion = r.transcripcion() == null ? "" : r.transcripcion();
        String hash = Muestreo.sha256(transcripcion);
        tx.executeWithoutResult(estado -> {
            movimientos.bloquear();
            List<Map<String, Object>> filas = jdbc.queryForList("""
                    UPDATE llamada_real SET estado = ?, respuesta = ?, origen = ?, transcripcion = ?, transcripcion_sha256 = ?,
                           inicio = to_timestamp(?::double precision), duracion_seg = ?::int, terminada_en = now(),
                           cantidad_reportada = ?::bigint, atributo_reportado = ?
                    WHERE conversacion = ? AND estado = 'en_curso'
                    RETURNING id, llamada_id, rol, telefono_final, inicio
                    """, r.estado(), r.respuesta(), r.origen(), transcripcion, hash, r.inicioUnix(), r.duracionSeg(),
                    r.cantidad(), r.atributo(), conversacion);
            if (filas.isEmpty()) {
                return;
            }
            Map<String, Object> f = filas.getFirst();
            String rol = (String) f.get("rol");
            Object inicio = f.get("inicio");
            movimientos.sellar(rol, "llamada real #%d %s | teléfono termina en %s | respuesta %s (%s)%s | transcripción sha256 %s | inicio %s | %s s"
                    .formatted((Long) f.get("id"), r.estado(), f.get("telefono_final"), r.respuesta(), r.origen(),
                            r.cantidad() == null ? "" : " | cantidad " + r.cantidad(), hash,
                            inicio == null ? "-" : ((Timestamp) inicio).toInstant(), r.duracionSeg() == null ? "-" : r.duracionSeg()));
            Long llamada = (Long) f.get("llamada_id");
            if (llamada != null && (CLARAS.contains(r.respuesta()) || r.cantidad() != null)
                    && Boolean.TRUE.equals(jdbc.queryForObject("SELECT respuesta IS NULL FROM llamada WHERE id = ?", Boolean.class, llamada))) {
                llamadas.responder(llamada, new Llamada.Reporte(CLARAS.contains(r.respuesta()) ? r.respuesta() : null,
                        r.cantidad(), r.atributo()));
            }
        });
    }

    public List<LlamadaReal> listar() {
        return jdbc.query("SELECT * FROM llamada_real ORDER BY id DESC LIMIT 50", LlamadaRealService::fila);
    }

    public LlamadaReal buscar(long id) {
        return jdbc.query("SELECT * FROM llamada_real WHERE id = ?", LlamadaRealService::fila, id).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("esa llamada real no existe"));
    }

    private static boolean rolValido(String rol) {
        return Set.of("coordinador", "actor", "revisor").contains(rol);
    }

    private static LlamadaReal fila(ResultSet rs, int n) throws SQLException {
        long llamada = rs.getLong("llamada_id");
        return new LlamadaReal(rs.getLong("id"), rs.wasNull() ? null : llamada, rs.getString("conversacion"),
                rs.getString("telefono_final"), rs.getString("estado"), rs.getString("respuesta"), rs.getString("origen"),
                rs.getString("transcripcion"), rs.getString("transcripcion_sha256"), instante(rs.getTimestamp("inicio")),
                (Integer) rs.getObject("duracion_seg"), instante(rs.getTimestamp("creada_en")),
                instante(rs.getTimestamp("terminada_en")), (Long) rs.getObject("cantidad_reportada"),
                rs.getString("atributo_reportado"));
    }

    private static Instant instante(Timestamp t) {
        return t == null ? null : t.toInstant();
    }
}
