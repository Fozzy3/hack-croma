package com.hackcroma.llamadas.application;

import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.blockchain.domain.Block;
import com.hackcroma.llamadas.domain.Muestreo;
import com.hackcroma.llamadas.domain.PesoRiesgo;
import com.hackcroma.llamadas.domain.Sorteo;
import com.hackcroma.shared.Movimientos;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Quién recibe la llamada lo decide un sorteo que nadie puede acomodar: compromiso y revelación.
 *
 * <ol>
 *   <li>Comprometer: se fija la lista de entregas (facturas sin bloqueo) con su peso de riesgo
 *       ({@link PesoRiesgo}) y se sella el SHA-256 de una semilla al azar, la regla, la huella de la lista
 *       y la de los pesos. La semilla queda guardada, sin salir por la API.</li>
 *   <li>Revelar: se sella la semilla y la selección. Cualquiera comprueba que el hash coincide, que el
 *       compromiso está antes en la cadena y recalcula la selección con {@link Muestreo}.</li>
 * </ol>
 *
 * Solo hay uno pendiente a la vez y cada compromiso queda en la cadena: sortear hasta que salga lo
 * conveniente se nota. Los pesos se congelan al comprometer: abrir o cerrar alertas después no cambia a quién
 * le toca. ponytail: la semilla la pone el servidor; para no confiar ni en él, mezclarla con un faro público
 * de azar (drand) que se conozca después del compromiso.
 */
@Service
public class SorteoService {

    private final JdbcTemplate jdbc;
    private final Movimientos movimientos;
    private final LedgerService ledger;
    private final Muestreo.Regla regla;
    private final JsonMapper json = JsonMapper.builder().build();

    public SorteoService(JdbcTemplate jdbc, Movimientos movimientos, LedgerService ledger,
                         @Value("${llamadas.muestreo.monto-siempre:50000000}") long montoSiempre,
                         @Value("${llamadas.muestreo.porcentaje:10}") int porcentaje) {
        this.jdbc = jdbc;
        this.movimientos = movimientos;
        this.ledger = ledger;
        this.regla = new Muestreo.Regla(montoSiempre, porcentaje);
    }

    public Muestreo.Regla regla() {
        return regla;
    }

    @Transactional
    public Sorteo comprometer(String rol) {
        movimientos.bloquear();
        List<Muestreo.Entrega> entregas = entregas();
        if (entregas.isEmpty()) {
            throw new IllegalArgumentException("no hay entregas para sortear");
        }
        String semilla = Muestreo.semilla();
        String hash = Muestreo.sha256(semilla);
        Map<String, List<String>> riesgos = entregas.stream().filter(e -> !e.riesgos().isEmpty())
                .collect(Collectors.toMap(e -> Long.toString(e.id()), Muestreo.Entrega::riesgos));
        long id;
        try {
            id = jdbc.queryForObject("""
                    INSERT INTO sorteo (semilla, semilla_sha256, monto_siempre, porcentaje, elegibles, pesos, riesgos, rol)
                    VALUES (?, ?, ?, ?, ?::bigint[], ?::int[], ?::jsonb, ?) RETURNING id""", Long.class, semilla, hash,
                    regla.montoSiempre(), regla.porcentaje(), arreglo(entregas.stream().map(e -> Long.toString(e.id())).toList()),
                    arreglo(entregas.stream().map(e -> Integer.toString(e.peso())).toList()), json.writeValueAsString(riesgos), rol);
        } catch (DuplicateKeyException e) {
            throw new IllegalArgumentException("ya hay un sorteo sin revelar: revélalo antes de sortear otro", e);
        }
        movimientos.sellar(rol, compromiso(id, hash, entregas.size(), Muestreo.huellaEntregas(entregas),
                Muestreo.huellaPesos(entregas)));
        return buscar(id);
    }

    @Transactional
    public Sorteo revelar(long id, String rol) {
        movimientos.bloquear();
        if (jdbc.update("UPDATE sorteo SET revelado_en = now() WHERE id = ? AND revelado_en IS NULL", id) == 0) {
            throw new IllegalArgumentException("ese sorteo no existe o ya se reveló");
        }
        Sorteo s = buscar(id);
        movimientos.sellar(rol, "sorteo #%d revelado | semilla %s | %d seleccionadas, lista sha256 %s"
                .formatted(id, s.semilla(), s.seleccion().size(), Muestreo.huellaSeleccion(s.seleccion())));
        return buscar(id);
    }

    public List<Sorteo> listar() {
        List<Fila> filas = jdbc.query("SELECT * FROM sorteo ORDER BY id DESC LIMIT 20", this::fila);
        List<Block> cadena = filas.stream().anyMatch(f -> f.revelado() != null) ? ledger.chain() : List.of();
        return filas.stream().map(f -> completar(f, cadena)).toList();
    }

    public Sorteo buscar(long id) {
        Fila f = jdbc.query("SELECT * FROM sorteo WHERE id = ?", this::fila, id).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("ese sorteo no existe"));
        return completar(f, f.revelado() == null ? List.of() : ledger.chain());
    }

    /**
     * Las entregas que cuentan: facturas que no quedaron bloqueadas, con su total, que no cambia, y el peso de
     * riesgo con los datos de este momento: alertas abiertas del proveedor, antigüedad de la empresa, última
     * comparación de cotizaciones del contrato, precio frente a la referencia y monto.
     */
    private List<Muestreo.Entrega> entregas() {
        return entregas("");
    }

    /** El peso de riesgo de una factura hoy. Sirve para mostrarlo; el que cuenta en un sorteo es el congelado. */
    public Muestreo.Entrega riesgo(long facturaId) {
        return entregas("AND f.id = ?", facturaId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no existe la factura " + facturaId));
    }

    private List<Muestreo.Entrega> entregas(String filtro, Object... args) {
        return jdbc.query("""
                SELECT f.id, f.total, a.precio_unitario, a.precio_referencia,
                       (SELECT count(*) FROM alerta x WHERE x.proveedor_id = a.proveedor_id AND x.estado = 'abierta') AS alertas,
                       COALESCE(p.fecha_creacion > (now() AT TIME ZONE 'America/Bogota')::date - INTERVAL '6 months', false) AS reciente,
                       (SELECT c.nivel FROM comparacion_colusion c WHERE c.asignacion_id = a.id ORDER BY c.id DESC LIMIT 1) AS colusion
                FROM factura f JOIN asignacion a ON a.id = f.asignacion_id LEFT JOIN proveedor p ON p.id = a.proveedor_id
                WHERE f.regla IS NULL\s""" + filtro + " ORDER BY f.id", (rs, n) -> new PesoRiesgo(rs.getInt("alertas"),
                        rs.getBoolean("reciente"), rs.getString("colusion"), rs.getLong("precio_unitario"),
                        (Long) rs.getObject("precio_referencia"), rs.getLong("total")).entrega(rs.getLong("id"), regla), args);
    }

    private static String arreglo(List<String> valores) {
        return "{" + String.join(",", valores) + "}";
    }

    /** Sin pesos (sorteos anteriores) el texto es el de antes, para que sigan verificando. */
    private static String compromiso(long id, String hash, int elegibles, String huella, String huellaPesos) {
        return "sorteo #%d comprometido | semilla sha256 %s".formatted(id, hash)
                + " | %d entregas, lista sha256 %s".formatted(elegibles, huella)
                + (huellaPesos == null ? "" : " | pesos sha256 " + huellaPesos);
    }

    private record Fila(long id, String semilla, String hash, Muestreo.Regla regla, Long[] elegibles, Integer[] pesos,
                        Map<String, List<String>> riesgos, Instant creado, Instant revelado) {
    }

    private Fila fila(ResultSet rs, int n) throws SQLException {
        Timestamp revelado = rs.getTimestamp("revelado_en");
        java.sql.Array pesos = rs.getArray("pesos");
        String riesgos = rs.getString("riesgos");
        return new Fila(rs.getLong("id"), rs.getString("semilla"), rs.getString("semilla_sha256"),
                new Muestreo.Regla(rs.getLong("monto_siempre"), rs.getInt("porcentaje")),
                (Long[]) rs.getArray("elegibles").getArray(), pesos == null ? null : (Integer[]) pesos.getArray(),
                riesgos == null ? Map.of() : json.readValue(riesgos, new TypeReference<Map<String, List<String>>>() { }),
                rs.getTimestamp("creado_en").toInstant(), revelado == null ? null : revelado.toInstant());
    }

    /** La semilla solo sale si ya se reveló. Los pesos son los congelados al comprometer, no los de hoy. */
    private Sorteo completar(Fila f, List<Block> cadena) {
        Map<Long, Long> totales = jdbc.query("SELECT id, total FROM factura WHERE id = ANY (?::bigint[])",
                (r, i) -> Map.entry(r.getLong("id"), r.getLong("total")),
                arreglo(Arrays.stream(f.elegibles()).map(String::valueOf).toList()))
                .stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        List<Muestreo.Entrega> entregas = new ArrayList<>();
        for (int i = 0; i < f.elegibles().length; i++) {
            long id = f.elegibles()[i];
            if (totales.containsKey(id)) {
                entregas.add(new Muestreo.Entrega(id, totales.get(id), f.pesos() == null ? 1 : f.pesos()[i],
                        f.riesgos().getOrDefault(Long.toString(id), List.of())));
            }
        }
        String huella = Muestreo.huellaEntregas(entregas);
        String huellaPesos = f.pesos() == null ? null : Muestreo.huellaPesos(entregas);
        String semilla = f.revelado() == null ? null : f.semilla();
        List<Muestreo.Seleccion> seleccion = semilla == null ? List.of() : Muestreo.seleccionar(semilla, f.regla(), entregas);
        boolean verificado = semilla != null && Muestreo.sha256(semilla).equals(f.hash())
                && selladoAntes(cadena, compromiso(f.id(), f.hash(), entregas.size(), huella, huellaPesos),
                "sorteo #%d revelado | semilla %s".formatted(f.id(), semilla));
        return new Sorteo(f.id(), f.hash(), semilla, f.regla().texto(), f.regla().montoSiempre(), f.regla().porcentaje(),
                entregas.size(), huella, huellaPesos, f.creado(), f.revelado(), entregas, seleccion, verificado);
    }

    /**
     * El compromiso, tal cual, está en la cadena antes que la revelación. Si se comprometió con pesos, borrarlos
     * de la base no lo deja pasar por uno de los anteriores (sin pesos).
     */
    private static boolean selladoAntes(List<Block> cadena, String compromiso, String revelacion) {
        boolean comprometido = false;
        boolean sinPesos = !compromiso.contains(" | pesos sha256 ");
        for (Block b : cadena) {
            if (!comprometido && b.content().startsWith(compromiso + " |")
                    && !(sinPesos && b.content().startsWith(compromiso + " | pesos sha256 "))) {
                comprometido = true;
            } else if (comprometido && b.content().startsWith(revelacion + " |")) {
                return true;
            }
        }
        return false;
    }
}
