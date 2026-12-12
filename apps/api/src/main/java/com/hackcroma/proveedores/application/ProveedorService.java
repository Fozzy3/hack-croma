package com.hackcroma.proveedores.application;

import static com.hackcroma.shared.Movimientos.texto;

import com.hackcroma.proveedores.domain.Nit;
import com.hackcroma.proveedores.domain.Proveedor;
import com.hackcroma.proveedores.domain.SolicitudProveedor;
import com.hackcroma.shared.Movimientos;
import com.hackcroma.shared.Parecido;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Inscribe proveedores y decide si pueden contratar (R3). Los datos son declarados hasta conectar Croma. */
@Service
public class ProveedorService {

    private final JdbcTemplate jdbc;
    private final Movimientos movimientos;

    public ProveedorService(JdbcTemplate jdbc, Movimientos movimientos) {
        this.jdbc = jdbc;
        this.movimientos = movimientos;
    }

    @Transactional
    public Proveedor inscribir(SolicitudProveedor s, String rol) {
        movimientos.bloquear();
        String nit = Nit.normalizar(s.nit());
        String direccion = texto(s.direccion(), "la dirección");
        LocalDate creacion = Movimientos.pasada(s.fechaCreacion(), "la fecha de creación");
        if (s.ciiu() == null || !s.ciiu().matches("\\d{4}")) {
            throw new IllegalArgumentException("la actividad CIIU va en cuatro dígitos");
        }
        if (s.contratosPrevios() < 0) {
            throw new IllegalArgumentException("los contratos previos no pueden ser negativos");
        }

        LocalDate hoy = Movimientos.hoy();
        Map<String, String> senales = new LinkedHashMap<>();
        if (s.antecedentes()) {
            senales.put("antecedentes", "Se declararon sanciones o inhabilidades vigentes.");
        } else {
            if (creacion.isAfter(hoy.minusMonths(6))) {
                senales.put("empresa_reciente", "Creada el %s, hace menos de seis meses.".formatted(creacion));
            }
            if (s.contratosPrevios() == 0) {
                senales.put("sin_contratos", "No registra contratos previos.");
            }
            if (!s.beneficiarios()) {
                senales.put("sin_beneficiarios", "No entregó la declaración de beneficiarios finales.");
            }
            List<String> vecinos = jdbc.queryForList("SELECT razon_social, direccion FROM proveedor ORDER BY id").stream()
                    .filter(p -> Parecido.direccion((String) p.get("direccion")).equals(Parecido.direccion(direccion)))
                    .map(p -> (String) p.get("razon_social")).toList();
            if (!vecinos.isEmpty()) {
                senales.put("direccion_repetida", "Tiene la misma dirección que %s, ya inscrito.".formatted(String.join(", ", vecinos)));
            }
        }

        String estado = s.antecedentes() ? "rechazado" : senales.isEmpty() ? "aprobado" : "revision";
        Politica politica = politica();
        Long maximo = hoy.isAfter(politica.fechaCorte()) ? politica.maximoTardio() : null;
        long id = movimientos.insertar("ya existe un proveedor con ese NIT", """
                INSERT INTO proveedor (nit, razon_social, fecha_creacion, ciiu, direccion, contratos_previos, beneficiarios,
                                       antecedentes, inscrito_en, monto_maximo, estado)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """, nit, texto(s.razonSocial(), "la razón social"), creacion, s.ciiu(), direccion, s.contratosPrevios(),
                s.beneficiarios(), s.antecedentes(), hoy, maximo, estado);
        movimientos.sellar(rol, "proveedor #%d inscrito | NIT %s | %s%s".formatted(id, nit,
                estado.equals("revision") ? "en revisión" : estado, maximo == null ? "" : " | máximo " + maximo));
        senales.forEach((tipo, evidencia) -> movimientos.alertar("proveedor", id, tipo, evidencia, rol));
        if (s.antecedentes()) {
            jdbc.update("""
                    UPDATE alerta SET estado = 'confirmada', justificacion = 'Rechazo automático', resuelta_en = now()
                    WHERE proveedor_id = ?""", id);
            movimientos.sellar(rol, "proveedor #%d rechazado por antecedentes".formatted(id));
        }
        return listar().stream().filter(p -> p.id() == id).findFirst().orElseThrow();
    }

    public List<Proveedor> listar() {
        return jdbc.query("""
                SELECT p.*, COALESCE((SELECT sum(a.valor) FROM asignacion a
                                      WHERE a.proveedor_id = p.id AND a.estado = 'aceptada'), 0)::bigint AS asignado
                FROM proveedor p ORDER BY p.id DESC
                """, (rs, n) -> new Proveedor(rs.getLong("id"), rs.getString("nit"), rs.getString("razon_social"),
                rs.getObject("fecha_creacion", LocalDate.class), rs.getString("ciiu"), rs.getString("direccion"),
                rs.getInt("contratos_previos"), rs.getBoolean("beneficiarios"), rs.getBoolean("antecedentes"),
                rs.getObject("inscrito_en", LocalDate.class), rs.getObject("monto_maximo", Long.class),
                rs.getLong("asignado"), rs.getString("estado")));
    }

    public Politica politica() {
        return jdbc.queryForObject("SELECT fecha_corte, maximo_tardio FROM emergencia WHERE id = 1",
                (rs, n) -> new Politica(rs.getObject("fecha_corte", LocalDate.class), rs.getLong("maximo_tardio")));
    }

    /** Aplica a las inscripciones siguientes; las anteriores conservan su condición. */
    @Transactional
    public void fijarPolitica(LocalDate fechaCorte, long maximoTardio, String rol) {
        movimientos.bloquear();
        if (fechaCorte == null || maximoTardio <= 0 || maximoTardio > Movimientos.VALOR_MAXIMO) {
            throw new IllegalArgumentException("la fecha de corte y un monto mayor que cero son obligatorios");
        }
        jdbc.update("UPDATE emergencia SET fecha_corte = ?, maximo_tardio = ? WHERE id = 1", fechaCorte, maximoTardio);
        movimientos.sellar(rol, "política de proveedores | corte %s | máximo tardío %d".formatted(fechaCorte, maximoTardio));
    }

    /** Quien se inscribe después de `fechaCorte` no puede acumular más de `maximoTardio`. */
    public record Politica(LocalDate fechaCorte, long maximoTardio) {
    }
}
