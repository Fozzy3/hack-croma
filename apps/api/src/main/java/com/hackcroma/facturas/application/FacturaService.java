package com.hackcroma.facturas.application;

import static com.hackcroma.shared.Movimientos.pesos;
import static com.hackcroma.shared.Movimientos.texto;

import com.hackcroma.cupo.application.CupoService;
import com.hackcroma.cupo.domain.ReglaIncumplida;
import com.hackcroma.facturas.domain.CobrosSecop;
import com.hackcroma.facturas.domain.Factura;
import com.hackcroma.facturas.domain.Factura.Pendiente;
import com.hackcroma.facturas.domain.SolicitudFactura;
import com.hackcroma.facturas.domain.SolicitudRecibido;
import com.hackcroma.facturas.domain.VerificadorDian;
import com.hackcroma.proveedores.domain.Nit;
import com.hackcroma.radar.application.RadarService;
import com.hackcroma.shared.Movimientos;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Factura, recibido y pago (R5). Nada se paga con un pendiente abierto. */
@Service
public class FacturaService {

    private static final String FALTA_LLAMAR = "Falta llamar a los beneficiarios";

    private final JdbcTemplate jdbc;
    private final Movimientos movimientos;
    private final CupoService cupo;
    private final VerificadorDian dian;
    private final ObjectProvider<CobrosSecop> cobros;
    private final ObjectProvider<RadarService> radar;

    public FacturaService(JdbcTemplate jdbc, Movimientos movimientos, CupoService cupo, VerificadorDian dian,
                          ObjectProvider<CobrosSecop> cobros, ObjectProvider<RadarService> radar) {
        this.jdbc = jdbc;
        this.movimientos = movimientos;
        this.cupo = cupo;
        this.dian = dian;
        this.cobros = cobros;
        this.radar = radar;
    }

    /** No lanza excepción si se bloquea: el intento se guarda y se sella como evidencia. */
    @Transactional
    public Factura registrar(SolicitudFactura s, String rol) {
        String nit = Nit.normalizar(s.nit());
        String numero = texto(s.numero(), "el número de la factura");
        String cufe = texto(s.cufe(), "el CUFE").toLowerCase(java.util.Locale.ROOT);
        if (!cufe.matches("[0-9a-f]{96}")) {
            throw new IllegalArgumentException("el CUFE tiene 96 caracteres, entre números y letras de la a a la f");
        }
        // Antes del bloqueo: son otros sistemas, y si tardan no pueden frenar los demás movimientos.
        VerificadorDian.Consulta enDian = dian.consultar(cufe, nit);
        Cobro cobro = cobroEnSecop(cufe);
        movimientos.bloquear();
        Contrato c = contrato(s.asignacionId());
        LocalDate fecha = Movimientos.pasada(s.fecha(), "la fecha de la factura");
        long total = Movimientos.multiplicar(s.cantidad(), s.precioUnitario());
        if ((s.maquinas() == null) != (s.dias() == null) || s.maquinas() != null && (s.maquinas() <= 0 || s.dias() <= 0)) {
            throw new IllegalArgumentException("las horas de maquinaria necesitan máquinas y días mayores que cero");
        }

        String regla = null;
        long faltante = 0;
        long excede = facturado(c.id()) + total - c.valor();
        if (jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM factura WHERE cufe = ? AND regla IS NULL)", Boolean.class, cufe)) {
            regla = "F1";
        } else if (enDian.estado() == VerificadorDian.Estado.NO_EXISTE) {
            regla = "F6";
        } else if (enDian.estado() == VerificadorDian.Estado.ANULADA) {
            regla = "F7";
        } else if (enDian.endosada()) {
            // RADIAN 037: la factura se vendió (factoring). Pagarle al proveedor sería pagarle a quien ya no es el dueño.
            regla = "F8";
        } else if (enDian.reclamada()) {
            regla = "F9";
        } else if (!nit.equals(c.nit())) {
            regla = "F3";
        } else if (excede > 0) {
            regla = "F2";
            faltante = excede;
        }
        // Se buscan antes de insertar, para que la factura no se compare consigo misma.
        List<String[]> alertas = regla == null ? alertas(s, c, numero, fecha, total) : new ArrayList<>();
        if (regla == null && cobro.alerta() != null) {
            alertas.add(cobro.alerta());
        }
        if (regla == null && enDian.estado() == VerificadorDian.Estado.SIN_RESPUESTA) {
            // Igual que SECOP sin respuesta: no se bloquea, pero el pago queda retenido hasta que alguien revise.
            alertas.add(new String[] {"dian_sin_verificar",
                    "No se pudo consultar la factura en la DIAN (Croma): falta confirmar que existe y que no tiene endoso ni reclamo."});
        }

        long id = movimientos.insertar(null, """
                INSERT INTO factura (asignacion_id, numero, cufe, fecha, cantidad, precio_unitario, total, maquinas, dias,
                                     estado, regla, faltante)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """, c.id(), numero, cufe, fecha, s.cantidad(), s.precioUnitario(), total, s.maquinas(), s.dias(),
                regla == null ? "registrada" : "bloqueada", regla, faltante);
        jdbc.update("INSERT INTO verificacion_factura (factura_id, dian, secop, radian) VALUES (?, ?, ?, ?)", id,
                enDian.estado().name().toLowerCase(java.util.Locale.ROOT), cobro.estado(),
                enDian.estado() == VerificadorDian.Estado.SIN_RESPUESTA ? null : String.join(",", enDian.eventos()));
        movimientos.sellar(rol, "factura #%d %s | asignación #%d | total %d | CUFE %s…%s".formatted(id,
                regla == null ? "registrada" : "bloqueada", c.id(), total, cufe.substring(0, 12),
                regla == null ? "" : " | regla " + regla));
        alertas.forEach(a -> movimientos.alertar("factura", id, a[0], a[1], rol));
        return buscar(id);
    }

    @Transactional
    public Factura recibir(long facturaId, SolicitudRecibido s, String rol) {
        movimientos.bloquear();
        Factura f = registrada(facturaId);
        Contrato c = contrato(f.asignacionId());
        if (c.rol().equals(rol)) {
            throw new ReglaIncumplida("F4", "El recibido lo confirma alguien distinto de quien pidió el gasto (%s)".formatted(rol), 0);
        }
        if (s.cantidad() <= 0 || s.cantidad() > f.cantidad() - f.recibida()) {
            throw new IllegalArgumentException("la cantidad recibida va de 1 a %d".formatted(f.cantidad() - f.recibida()));
        }
        long id = movimientos.insertar(null, """
                INSERT INTO recibido (factura_id, recibe, fecha, cantidad, soporte, rol) VALUES (?, ?, ?, ?, ?, ?) RETURNING id
                """, facturaId, texto(s.recibe(), "quién recibe"), Movimientos.pasada(s.fecha(), "la fecha del recibido"),
                s.cantidad(), texto(s.soporte(), "el soporte"), texto(rol, "el rol"));
        movimientos.sellar(rol, "recibido #%d | factura #%d | cantidad %d de %d".formatted(id, facturaId, s.cantidad(), f.cantidad()));
        // La comunidad pudo decir «no llegó» antes de que alguien firmara el recibido: ahora sí cuenta.
        radar.ifAvailable(r -> r.evaluar(f.asignacionId(), null, null));
        return buscar(facturaId);
    }

    /** Registra el pago; el giro lo hace la entidad en su propio sistema. */
    @Transactional
    public Factura pagar(long id, String rol) {
        // Antes del bloqueo, como al registrar. El endoso o el reclamo pueden llegar después de registrada la factura.
        Factura antes = registrada(id);
        boolean sinDian = radianAntesDePagar(antes, contrato(antes.asignacionId()).nit());
        movimientos.bloquear();
        Factura f = registrada(id);
        if (entregaFantasma(id)) {
            throw new ReglaIncumplida("F10", "%s: esta factura tiene la alerta abierta y su pago queda retenido hasta que un supervisor "
                    .formatted(mensaje("F10")) + "la resuelva. Los demás pagos del proveedor siguen", 0).sobre("factura", id);
        }
        if (!f.pendientes().isEmpty()) {
            throw new ReglaIncumplida("F5", "Pago frenado: " + f.pendientes().stream().map(Pendiente::motivo)
                    .collect(Collectors.joining("; ")), 0);
        }
        jdbc.update("UPDATE factura SET estado = 'pagada' WHERE id = ?", id);
        // Un contrato ya asignado se honra aunque su rubro pase del tope (C5); queda dicho en la auditoría.
        long rubro = contrato(f.asignacionId()).rubroId();
        long excedente = cupo.cuadre().rubros().stream().filter(r -> r.id() == rubro).findFirst().orElseThrow().excedente();
        movimientos.sellar(rol, "factura #%d pagada | asignación #%d | total %d%s%s".formatted(id, f.asignacionId(), f.total(),
                sinDian ? " | sin verificar en la DIAN, la aprobó el supervisor" : "",
                excedente > 0 ? " | rubro #%d excedido en %d".formatted(rubro, excedente) : ""));
        return buscar(id);
    }

    /**
     * F10: la comunidad dijo «no llegó» sobre la entrega de esta factura, que ya tenía recibido (radar ciudadano,
     * alerta {@code entrega_fantasma}). Retiene solo este pago, hasta que un supervisor resuelva la alerta: tres
     * reportes sin verificar no deben bastar para congelar todo lo que se le debe a un proveedor.
     */
    private boolean entregaFantasma(long facturaId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM alerta l WHERE l.tipo = 'entrega_fantasma' AND l.estado = 'abierta'
                               AND l.factura_id = ?)""", Boolean.class, facturaId));
    }

    /**
     * Frena el pago si RADIAN tiene un endoso (037) o un reclamo (031), o si la DIAN no responde. Si tampoco respondió al
     * registrarla y el supervisor liberó esa alerta con su motivo, el pago sigue: devuelve true y queda dicho en la auditoría.
     */
    private boolean radianAntesDePagar(Factura f, String nit) {
        VerificadorDian.Consulta c = dian.consultar(f.cufe(), nit);
        if (c.endosada()) {
            throw new ReglaIncumplida("F8", mensaje("F8"), 0);
        }
        if (c.reclamada()) {
            throw new ReglaIncumplida("F9", mensaje("F9"), 0);
        }
        if (c.estado() == VerificadorDian.Estado.SIN_RESPUESTA && jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM alerta WHERE factura_id = ? AND tipo = 'dian_sin_verificar'
                               AND estado = 'liberada')""", Boolean.class, f.id())) {
            return true;
        }
        if (c.estado() != VerificadorDian.Estado.VALIDA) {
            throw new ReglaIncumplida("F5", "Pago frenado: la DIAN %s. Intente de nuevo.".formatted(
                    c.estado() == VerificadorDian.Estado.SIN_RESPUESTA ? "no respondió" : "ya no la reporta como válida"), 0);
        }
        return false;
    }

    public List<Factura> listar() {
        return consultar("ORDER BY f.id DESC LIMIT 500");
    }

    public static String mensaje(String regla) {
        return switch (regla) {
            case "F1" -> "Ese CUFE ya está registrado: la factura es duplicada";
            case "F3" -> "El NIT de la factura no es el del proveedor del contrato";
            case "F6" -> "La DIAN no tiene una factura con ese CUFE";
            case "F7" -> "La factura está anulada en la DIAN";
            case "F8" -> "La factura tiene un endoso en RADIAN (evento 037): el pago le corresponde a otro, no al proveedor";
            case "F9" -> "La factura tiene un reclamo en RADIAN (evento 031): el comprador la objetó";
            case "F10" -> "La comunidad reporta que la entrega no llegó";
            default -> "La factura supera lo que queda del contrato";
        };
    }

    /** `alerta` es null si no hay nada que revisar. */
    private record Cobro(String estado, String[] alerta) {
    }

    private Cobro cobroEnSecop(String cufe) {
        CobrosSecop fuente = cobros.getIfAvailable();
        if (fuente == null || !fuente.disponible(cufe)) {
            return new Cobro("sin_consultar", null);
        }
        try {
            return fuente.buscar(cufe).map(donde -> new Cobro("cobrada",
                            new String[] {"cobrada_en_secop", "Esta factura ya se cobró en SECOP: está en %s.".formatted(donde)}))
                    .orElse(new Cobro("sin_cobros", null));
        } catch (RuntimeException e) {
            LoggerFactory.getLogger(getClass()).warn("no se pudo consultar un CUFE en SECOP: {}", e.getMessage());
            return new Cobro("sin_consultar", new String[] {"cobro_sin_verificar", "No se pudo consultar si esta factura ya se cobró en SECOP."});
        }
    }

    private List<String[]> alertas(SolicitudFactura s, Contrato c, String numero, LocalDate fecha, long total) {
        List<String[]> lista = new ArrayList<>();
        List<Map<String, Object>> parecidas = jdbc.queryForList("""
                SELECT f.numero, regexp_replace(lower(f.numero), '[^a-z0-9]', '', 'g') = regexp_replace(lower(?), '[^a-z0-9]', '', 'g') AS mismo
                FROM factura f JOIN asignacion a ON a.id = f.asignacion_id
                WHERE a.proveedor_id = ? AND f.estado IN ('registrada', 'pagada')
                  AND (regexp_replace(lower(f.numero), '[^a-z0-9]', '', 'g') = regexp_replace(lower(?), '[^a-z0-9]', '', 'g')
                       OR (f.total = ? AND abs(f.fecha - ?::date) <= 7))
                ORDER BY mismo DESC, f.id LIMIT 1
                """, numero, c.proveedorId(), numero, total, fecha);
        if (!parecidas.isEmpty()) {
            Object otra = parecidas.getFirst().get("numero");
            lista.add(new String[] {"posible_duplicada", (Boolean) parecidas.getFirst().get("mismo")
                    ? "El proveedor ya tiene una factura con el número %s.".formatted(otra)
                    : "Mismo proveedor y valor que la factura %s, con siete días o menos de diferencia.".formatted(otra)});
        }
        if (s.precioUnitario() > c.precio()) {
            lista.add(new String[] {"sobreprecio", "Precio unitario de %s; el contrato lo fijó en %s."
                    .formatted(pesos(s.precioUnitario()), pesos(c.precio()))});
        } else if (c.referencia() != null) {
            // Misma banda ajustada por el municipio del contrato que se usó al asignar.
            var banda = com.hackcroma.cupo.domain.BandaPrecio.de(c.referencia(), c.municipio());
            if (banda.excede(s.precioUnitario())) {
                lista.add(new String[] {"sobreprecio", banda.explicar(s.precioUnitario(), c.item())});
            }
        }
        LocalDate inicio = jdbc.queryForObject("SELECT fecha_inicio FROM emergencia WHERE id = 1", LocalDate.class);
        if (fecha.isBefore(inicio)) {
            lista.add(new String[] {"fecha_anterior", "La factura es del %s; la emergencia empezó el %s.".formatted(fecha, inicio)});
        }
        if (s.maquinas() != null && s.cantidad() > 24L * s.maquinas() * s.dias()) {
            lista.add(new String[] {"cantidad_imposible", "Cobra %d horas; %d máquina(s) en %d día(s) suman máximo %d."
                    .formatted(s.cantidad(), s.maquinas(), s.dias(), 24L * s.maquinas() * s.dias())});
        }
        return lista;
    }

    private long facturado(long asignacionId) {
        return jdbc.queryForObject("""
                SELECT COALESCE(sum(total), 0)::bigint FROM factura
                WHERE asignacion_id = ? AND estado IN ('registrada', 'pagada')""", Long.class, asignacionId);
    }

    private record Contrato(long id, long rubroId, long valor, long precio, Long referencia, String rol, long proveedorId, String nit,
                            String municipio, String item) {
    }

    private Contrato contrato(long id) {
        return jdbc.query("""
                SELECT a.*, p.nit FROM asignacion a JOIN proveedor p ON p.id = a.proveedor_id
                WHERE a.id = ? AND a.estado = 'aceptada'
                """, (rs, n) -> new Contrato(id, rs.getLong("rubro_id"), rs.getLong("valor"), rs.getLong("precio_unitario"),
                rs.getObject("precio_referencia", Long.class), rs.getString("rol"), rs.getLong("proveedor_id"), rs.getString("nit"),
                rs.getString("municipio"), rs.getString("item")), id)
                .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("no hay un contrato aceptado con ese id"));
    }

    private Factura registrada(long id) {
        Factura f = buscar(id);
        if (!f.estado().equals("registrada")) {
            throw new IllegalArgumentException("la factura está " + f.estado());
        }
        return f;
    }

    public Factura buscar(long id) {
        return consultar("WHERE f.id = ?", id).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no existe la factura " + id));
    }

    private List<Factura> consultar(String filtro, Object... args) {
        Map<Long, List<Pendiente>> abiertas = jdbc.queryForList("""
                SELECT factura_id, evidencia, (now()::date - creada_en::date) AS dias FROM alerta
                WHERE estado = 'abierta' AND factura_id IS NOT NULL ORDER BY id
                """).stream().collect(Collectors.groupingBy(a -> (Long) a.get("factura_id"), Collectors.mapping(
                        a -> new Pendiente(Factura.ALERTA + a.get("evidencia"), "supervisor", (Integer) a.get("dias")), Collectors.toList())));
        return jdbc.query("""
                SELECT f.*, p.nit, v.dian, v.secop, (now()::date - f.creada_en::date) AS espera,
                       COALESCE((SELECT sum(r.cantidad) FROM recibido r WHERE r.factura_id = f.id), 0)::bigint AS recibida,
                       (SELECT count(*) FROM llamada l WHERE l.factura_id = f.id AND l.respuesta IS NULL) AS sin_contestar,
                       EXISTS (SELECT 1 FROM llamada l WHERE l.factura_id = f.id) AS llamada
                FROM factura f JOIN asignacion a ON a.id = f.asignacion_id
                LEFT JOIN proveedor p ON p.id = a.proveedor_id
                LEFT JOIN verificacion_factura v ON v.factura_id = f.id
                """ + filtro, (rs, n) -> {
                    long id = rs.getLong("id");
                    long falta = rs.getLong("cantidad") - rs.getLong("recibida");
                    List<Pendiente> pendientes = new ArrayList<>();
                    if (rs.getString("estado").equals("registrada")) {
                        pendientes.addAll(abiertas.getOrDefault(id, List.of()));
                        if (falta > 0) {
                            pendientes.add(new Pendiente("Falta el recibido de %d de %d".formatted(falta, rs.getLong("cantidad")),
                                    "supervisor", rs.getInt("espera")));
                        }
                        if (rs.getLong("sin_contestar") > 0) {
                            pendientes.add(new Pendiente("Falta que conteste %d beneficiario".formatted(rs.getLong("sin_contestar")),
                                    "la llamada en curso", rs.getInt("espera")));
                        }
                        // De último: se llama cuando lo demás ya está en regla.
                        if (pendientes.isEmpty() && !rs.getBoolean("llamada")) {
                            pendientes.add(new Pendiente(FALTA_LLAMAR, "supervisor", rs.getInt("espera")));
                        }
                    }
                    return new Factura(id, rs.getLong("asignacion_id"), rs.getString("numero"), rs.getString("cufe"),
                            rs.getObject("fecha", LocalDate.class), rs.getLong("cantidad"), rs.getLong("precio_unitario"),
                            rs.getLong("total"), rs.getString("estado"), rs.getString("regla"), rs.getLong("faltante"),
                            rs.getLong("recibida"), pendientes, rs.getString("dian"),
                            dian.simulada(rs.getString("nit")), rs.getString("secop"));
                }, args);
    }
}
