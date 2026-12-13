package com.hackcroma.llamadas.application;

import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.blockchain.domain.Block;
import com.hackcroma.llamadas.domain.Muestreo;
import com.hackcroma.llamadas.domain.Sorteo;
import com.hackcroma.shared.Movimientos;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quién recibe la llamada lo decide un sorteo que nadie puede acomodar: compromiso y revelación.
 *
 * <ol>
 *   <li>Comprometer: se fija la lista de entregas (facturas sin bloqueo) y se sella el SHA-256 de una semilla
 *       al azar, la regla y la huella de la lista. La semilla queda guardada, sin salir por la API.</li>
 *   <li>Revelar: se sella la semilla y la selección. Cualquiera comprueba que el hash coincide, que el
 *       compromiso está antes en la cadena y recalcula la selección con {@link Muestreo}.</li>
 * </ol>
 *
 * Solo hay uno pendiente a la vez y cada compromiso queda en la cadena: sortear hasta que salga lo
 * conveniente se nota. ponytail: la semilla la pone el servidor; para no confiar ni en él, mezclarla con
 * un faro público de azar (drand) que se conozca después del compromiso.
 */
@Service
public class SorteoService {

    private final JdbcTemplate jdbc;
    private final Movimientos movimientos;
    private final LedgerService ledger;
    private final Muestreo.Regla regla;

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
        long id;
        try {
            id = jdbc.queryForObject("""
                    INSERT INTO sorteo (semilla, semilla_sha256, monto_siempre, porcentaje, elegibles, rol)
                    VALUES (?, ?, ?, ?, ?::bigint[], ?) RETURNING id""", Long.class, semilla, hash, regla.montoSiempre(),
                    regla.porcentaje(), "{" + String.join(",", entregas.stream().map(e -> Long.toString(e.id())).toList()) + "}",
                    rol);
        } catch (DuplicateKeyException e) {
            throw new IllegalArgumentException("ya hay un sorteo sin revelar: revélalo antes de sortear otro", e);
        }
        movimientos.sellar(rol, compromiso(id, hash, entregas.size(), Muestreo.huellaEntregas(entregas)));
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
        List<Fila> filas = jdbc.query("SELECT * FROM sorteo ORDER BY id DESC LIMIT 20", SorteoService::fila);
        List<Block> cadena = filas.stream().anyMatch(f -> f.revelado() != null) ? ledger.chain() : List.of();
        return filas.stream().map(f -> completar(f, cadena)).toList();
    }

    public Sorteo buscar(long id) {
        Fila f = jdbc.query("SELECT * FROM sorteo WHERE id = ?", SorteoService::fila, id).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("ese sorteo no existe"));
        return completar(f, f.revelado() == null ? List.of() : ledger.chain());
    }

    /** Las entregas que cuentan: facturas que no quedaron bloqueadas, con su total, que no cambia. */
    private List<Muestreo.Entrega> entregas() {
        return jdbc.query("SELECT id, total FROM factura WHERE regla IS NULL ORDER BY id",
                (rs, n) -> new Muestreo.Entrega(rs.getLong("id"), rs.getLong("total")));
    }

    private static String compromiso(long id, String hash, int elegibles, String huella) {
        return "sorteo #%d comprometido | semilla sha256 %s".formatted(id, hash)
                + " | %d entregas, lista sha256 %s".formatted(elegibles, huella);
    }

    private record Fila(long id, String semilla, String hash, Muestreo.Regla regla, Long[] elegibles,
                        Instant creado, Instant revelado) {
    }

    private static Fila fila(ResultSet rs, int n) throws SQLException {
        Timestamp revelado = rs.getTimestamp("revelado_en");
        return new Fila(rs.getLong("id"), rs.getString("semilla"), rs.getString("semilla_sha256"),
                new Muestreo.Regla(rs.getLong("monto_siempre"), rs.getInt("porcentaje")),
                (Long[]) rs.getArray("elegibles").getArray(), rs.getTimestamp("creado_en").toInstant(),
                revelado == null ? null : revelado.toInstant());
    }

    /** La semilla solo sale si ya se reveló. */
    private Sorteo completar(Fila f, List<Block> cadena) {
        List<Muestreo.Entrega> entregas = jdbc.query("""
                SELECT id, total FROM factura WHERE id = ANY (?::bigint[]) ORDER BY id""",
                (r, i) -> new Muestreo.Entrega(r.getLong("id"), r.getLong("total")),
                "{" + String.join(",", Arrays.stream(f.elegibles()).map(String::valueOf).toList()) + "}");
        String huella = Muestreo.huellaEntregas(entregas);
        String semilla = f.revelado() == null ? null : f.semilla();
        List<Muestreo.Seleccion> seleccion = semilla == null ? List.of() : Muestreo.seleccionar(semilla, f.regla(), entregas);
        boolean verificado = semilla != null && Muestreo.sha256(semilla).equals(f.hash())
                && selladoAntes(cadena, compromiso(f.id(), f.hash(), entregas.size(), huella),
                "sorteo #%d revelado | semilla %s".formatted(f.id(), semilla));
        return new Sorteo(f.id(), f.hash(), semilla, f.regla().texto(), f.regla().montoSiempre(), f.regla().porcentaje(),
                entregas.size(), huella, f.creado(), f.revelado(), seleccion, verificado);
    }

    /** El compromiso, tal cual, está en la cadena antes que la revelación. */
    private static boolean selladoAntes(List<Block> cadena, String compromiso, String revelacion) {
        boolean comprometido = false;
        for (Block b : cadena) {
            if (!comprometido && b.content().startsWith(compromiso + " |")) {
                comprometido = true;
            } else if (comprometido && b.content().startsWith(revelacion + " |")) {
                return true;
            }
        }
        return false;
    }
}
