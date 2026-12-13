package com.hackcroma.cupo.application;

import com.hackcroma.colusion.application.ColusionService;
import com.hackcroma.colusion.domain.Colusion;
import com.hackcroma.cupo.domain.MetricaReto;
import com.hackcroma.cupo.domain.Asignacion;
import com.hackcroma.cupo.domain.CompraDuplicada;
import com.hackcroma.cupo.domain.Cuadre;
import com.hackcroma.cupo.domain.Fase;
import com.hackcroma.cupo.domain.PreciosReferencia;
import com.hackcroma.cupo.domain.PreciosReferencia.Referencia;
import com.hackcroma.cupo.domain.ReglaIncumplida;
import com.hackcroma.cupo.domain.Rubro;
import com.hackcroma.cupo.domain.SolicitudAsignacion;
import com.hackcroma.reputacion.application.ReputacionService;
import com.hackcroma.shared.ListaBlanca;
import com.hackcroma.shared.Movimientos;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static com.hackcroma.shared.Movimientos.pesos;
import static com.hackcroma.shared.Movimientos.texto;

/**
 * El cupo dinámico. Toda escritura toma primero el candado de la emergencia, así
 * dos operaciones simultáneas nunca deciden sobre el mismo saldo, y sella su
 * movimiento en la cadena dentro de la misma transacción.
 */
@Service
public class CupoService {

    private final JdbcTemplate jdbc;
    private final Movimientos movimientos;
    private final ObjectProvider<PreciosReferencia> precios;
    private final ColusionService colusiones;
    private final FasesUrgencia fases;

    /** Días en que dos actores comprando lo mismo para el mismo municipio abren `compra_duplicada_actores`. */
    @org.springframework.beans.factory.annotation.Value("${tres-w.ventana-dias:30}")
    private int ventanaDuplicadas;

    /** P3. Por campo, para no tocar el constructor que otros cambian. */
    @org.springframework.beans.factory.annotation.Autowired
    private ReputacionService reputacion;

    public CupoService(JdbcTemplate jdbc, Movimientos movimientos, ObjectProvider<PreciosReferencia> precios,
                       ColusionService colusiones, FasesUrgencia fases) {
        this.jdbc = jdbc;
        this.movimientos = movimientos;
        this.precios = precios;
        this.colusiones = colusiones;
        this.fases = fases;
    }

    @Transactional
    public long crearActor(String nombre, String tipo, String rol) {
        movimientos.bloquear();
        exigirLibre("actor", nombre);
        if (tipo == null || !List.of("publico", "privado", "ong", "cooperante").contains(tipo)) {
            throw new IllegalArgumentException("el tipo debe ser publico, privado, ong o cooperante");
        }
        long id = movimientos.insertar("ya existe un actor con ese nombre",
                "INSERT INTO actor (nombre, tipo) VALUES (?, ?) RETURNING id", texto(nombre, "el nombre"), tipo);
        movimientos.sellar(rol, "actor #%d registrado | tipo %s".formatted(id, tipo));
        return id;
    }

    /** Queda pendiente: no mueve los topes hasta que quien coordina verifique el respaldo. */
    @Transactional
    public long comprometer(long actorId, long valor, String respaldo, String rol) {
        movimientos.bloquear();
        exigirExiste("actor", actorId);
        long antes = total();
        if (valor <= 0 || valor > Movimientos.VALOR_MAXIMO - antes) {
            throw new IllegalArgumentException("el valor debe ser mayor que cero y razonable para la emergencia");
        }
        long id = movimientos.insertar(null, "INSERT INTO compromiso (actor_id, valor, respaldo) VALUES (?, ?, ?) RETURNING id",
                actorId, valor, texto(respaldo, "el documento de respaldo"));
        movimientos.sellar(rol, "compromiso #%d por verificar | actor #%d | valor %d".formatted(id, actorId, valor));
        return id;
    }

    @Transactional
    public void verificar(long compromisoId, String rol) {
        if (!"coordinador".equals(rol)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "solo quien coordina verifica un compromiso");
        }
        movimientos.bloquear();
        long antes = total();
        if (compromiso(compromisoId).verificado()) {
            throw new IllegalArgumentException("ese compromiso ya está verificado");
        }
        jdbc.update("UPDATE compromiso SET verificado = true WHERE id = ?", compromisoId);
        movimientos.sellar(rol, "compromiso #%d verificado | total %d -> %d".formatted(compromisoId, antes, total()));
    }

    /**
     * `valor` null retira todo. Lo que el actor ya contrató no se retira (C10). El total baja
     * aunque algún rubro quede por encima de su tope: lo ya asignado se respeta (C5).
     */
    @Transactional
    public void retirar(long compromisoId, Long valor, String motivo, String rol) {
        movimientos.bloquear();
        long antes = total();
        String razon = texto(motivo, "el motivo");
        Compromiso c = compromiso(compromisoId);
        long retira = valor == null ? c.valor() : valor;
        if (retira <= 0 || retira > c.valor()) {
            throw new IllegalArgumentException("el valor a retirar va de 1 a %d".formatted(c.valor()));
        }
        long contratado = c.verificado() ? retira - saldoActor(c.actorId()) : 0;
        if (contratado > 0) {
            throw new ReglaIncumplida("C10", "El actor ya contrató parte de ese dinero", contratado);
        }
        if (retira == c.valor()) {
            jdbc.update("UPDATE compromiso SET vigente = false WHERE id = ?", compromisoId);
        } else {
            jdbc.update("UPDATE compromiso SET valor = valor - ? WHERE id = ?", retira, compromisoId);
        }
        movimientos.sellar(rol, "compromiso #%d | retiro de %d, quedan %d | total %d -> %d | motivo: %s"
                .formatted(compromisoId, retira, c.valor() - retira, antes, total(), razon));
    }

    /** `ciiu` son las divisiones de actividad que corresponden al rubro, por ejemplo "36,42". Vacío no compara. */
    @Transactional
    public long crearRubro(String nombre, int porcentajePb, String ciiu, String rol) {
        movimientos.bloquear();
        if (porcentajePb < 0 || porcentajePb > Rubro.CIEN_POR_CIENTO) {
            throw new IllegalArgumentException("el porcentaje va de 0 a 10000 puntos básicos");
        }
        exigirLibre("rubro", nombre);
        String divisiones = ciiu == null ? "" : ciiu.replace(" ", "");
        if (!divisiones.matches("(\\d{2}(,\\d{2})*)?")) {
            throw new IllegalArgumentException("las divisiones CIIU van de dos dígitos y separadas por comas, por ejemplo 36,42");
        }
        exigirReserva(porcentajePb);
        long id = movimientos.insertar("ya existe un rubro con ese nombre",
                "INSERT INTO rubro (nombre, porcentaje_pb, ciiu) VALUES (?, ?, ?) RETURNING id",
                texto(nombre, "el nombre"), porcentajePb, divisiones);
        movimientos.sellar(rol, "rubro #%d creado | puntos 0 -> %d".formatted(id, porcentajePb));
        return id;
    }

    /** `origenId` o `destinoId` en null significa la reserva sin repartir. */
    @Transactional
    public void moverPuntos(Long origenId, Long destinoId, int puntosPb, String motivo, String rol) {
        movimientos.bloquear();
        String razon = texto(motivo, "el motivo");
        if (puntosPb <= 0 || puntosPb > Rubro.CIEN_POR_CIENTO) {
            throw new IllegalArgumentException("los puntos a mover van de 1 a 10000");
        }
        if (java.util.Objects.equals(origenId, destinoId)) {
            throw new IllegalArgumentException("el origen y el destino deben ser distintos");
        }
        Cuadre cuadre = cuadre();
        String detalle = "";
        if (origenId == null) {
            exigirReserva(puntosPb);
        } else {
            Rubro origen = buscar(cuadre, origenId);
            int nuevo = origen.porcentajePb() - puntosPb;
            if (nuevo < 0) {
                throw new ReglaIncumplida("C3", "%s solo tiene %d puntos".formatted(origen.nombre(), origen.porcentajePb()), 0);
            }
            long faltante = origen.asignado() - Rubro.tope(cuadre.total(), nuevo);
            if (faltante > 0) {
                throw new ReglaIncumplida("C7", "%s quedaría por debajo de lo ya asignado".formatted(origen.nombre()), faltante);
            }
            detalle += cambiarPuntos(origen, nuevo);
        }
        if (destinoId != null) {
            Rubro destino = buscar(cuadre, destinoId);
            detalle += cambiarPuntos(destino, destino.porcentajePb() + puntosPb);
        }
        movimientos.sellar(rol, "puntos movidos%s | motivo: %s".formatted(detalle, razon));
    }

    /** No lanza excepción si se bloquea: el intento se guarda y se sella como evidencia. */
    @Transactional
    public Asignacion asignar(SolicitudAsignacion s, String rol) {
        return asignar(s, rol, null);
    }

    /**
     * `fecha` null es hoy. Otra fecha solo la acepta el simulador de fases, que deshace la transacción:
     * una petición normal no puede fechar hacia atrás una operación real.
     */
    @Transactional
    public Asignacion asignar(SolicitudAsignacion s, String rol, LocalDate fecha) {
        Fase fase = fases.fase(FasesUrgencia.fechaDeEvaluacion(fecha));
        if ("supervisor".equals(rol) || "tesorero".equals(rol)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "quien supervisa o paga no pide el gasto");
        }
        String item = texto(s.item(), "el ítem");
        String unidad = texto(s.unidad(), "la unidad");
        // Antes del bloqueo: es otra base, y si tarda no puede frenar los demás movimientos.
        Referencia referencia = null;
        Map<String, String> senales = new LinkedHashMap<>();
        try {
            PreciosReferencia consulta = com.hackcroma.cupo.domain.PreciosDeEnsayo.o(precios::getIfAvailable);
            referencia = consulta == null ? null : consulta.mediana(item, unidad).orElse(null);
            if (referencia == null) {
                senales.put("sin_referencia", "No hay precio de referencia para «%s» por %s; se pide a %s."
                        .formatted(item, unidad, pesos(s.precioUnitario())));
            }
        } catch (RuntimeException e) {
            senales.put("precio_sin_verificar", "No se pudo consultar el precio de referencia de «%s».".formatted(item));
        }
        // La banda se ajusta por la geografía del municipio (ver Geografia): la vereda remota no paga precio de Cali.
        com.hackcroma.cupo.domain.BandaPrecio banda = referencia == null ? null
                : com.hackcroma.cupo.domain.BandaPrecio.de(referencia.mediana(), s.municipio());
        if (banda != null && banda.excede(s.precioUnitario())) {
            senales.put("sobreprecio", banda.explicar(s.precioUnitario(), referencia.item()));
        }
        // Las cotizaciones que compitieron: si los datos no sirven, 400 antes de tocar nada.
        Colusion colusion = s.conCotizaciones() ? colusiones.analizar(s.cotizaciones()) : null;
        boolean colusionRoja = colusion != null && "rojo".equals(colusion.nivel());

        movimientos.bloquear();
        exigirExiste("actor", s.actorId());
        Rubro rubro = buscar(cuadre(), s.rubroId());
        Map<String, Object> proveedor = proveedor(s.proveedorId());
        long valor = Movimientos.multiplicar(s.cantidad(), s.precioUnitario());

        Fallo fallo = "aprobado".equals(proveedor.get("estado"))
                ? evaluar(s.proveedorId(), s.actorId(), rubro, valor)
                : new Fallo("P1", 0);
        // La urgencia que se vence (FasesUrgencia): su regla va primero, sin base legal no hay contratación directa.
        Fase.Evaluacion urgencia = fase.evaluar(valor, s.justificacion());
        if (urgencia.regla() != null) {
            fallo = new Fallo(urgencia.regla(), urgencia.faltante());
        } else if (urgencia.revision() != null) {
            senales.put("urgencia_sin_justificacion_reforzada", urgencia.revision());
        }

        String ciiu = (String) proveedor.get("ciiu");
        if (!rubro.ciiu().isEmpty() && !List.of(rubro.ciiu().split(",")).contains(ciiu.substring(0, 2))) {
            senales.put("actividad_distinta", "La actividad CIIU %s del proveedor no corresponde al rubro %s (%s)."
                    .formatted(ciiu, rubro.nombre(), rubro.ciiu()));
        }
        String municipio = texto(s.municipio(), "el municipio");
        String repetida = compraDeOtroActor(s.actorId(), rubro, municipio, item, valor);
        if (repetida != null) {
            senales.put(CompraDuplicada.TIPO, repetida);
        }

        // Colusión en rojo retiene el contrato para el supervisor; en amarillo solo abre la alerta.
        String estado = fallo != null ? "bloqueada" : senales.isEmpty() && !colusionRoja ? "aceptada" : "revision";
        long id = movimientos.insertar(null, """
                INSERT INTO asignacion (actor_id, rubro_id, proveedor_id, proveedor, municipio, item, unidad, cantidad,
                                        precio_unitario, valor, acto, precio_referencia, rol, estado, regla, faltante)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """, s.actorId(), s.rubroId(), s.proveedorId(), proveedor.get("razon_social"),
                municipio, item, unidad, s.cantidad(), s.precioUnitario(), valor,
                texto(s.acto(), "el acto que justifica el contrato"), referencia == null ? null : referencia.mediana(), texto(rol, "el rol"), estado,
                fallo == null ? null : fallo.regla(), fallo == null ? 0 : fallo.faltante());
        fases.registrar(id, fase, s.justificacion());
        movimientos.sellar(rol, "asignación #%d %s | actor #%d | rubro #%d | proveedor #%d | valor %d%s".formatted(id,
                estado.equals("revision") ? "en revisión" : estado, s.actorId(), s.rubroId(), s.proveedorId(), valor,
                fallo == null ? "" : " | regla %s | faltan %d".formatted(fallo.regla(), fallo.faltante())));
        if (fallo == null) {
            senales.forEach((tipo, evidencia) -> movimientos.alertar("asignacion", id, tipo, evidencia, rol));
        }
        if (colusion != null) {
            // Se guarda y se sella aunque el contrato quede bloqueado por otra regla: es evidencia.
            var comparacion = colusiones.registrar(s.cotizaciones(), colusion, id, rol);
            if (fallo == null && !"verde".equals(colusion.nivel())) {
                movimientos.alertar("asignacion", id, "colusion_" + colusion.nivel(), ColusionService.resumen(comparacion), rol);
            }
        }
        return asignacion(id);
    }

    /**
     * Otro actor ya compró algo parecido para el mismo municipio dentro de la ventana (`tres-w.ventana-dias`,
     * umbrales propuestos). La evidencia nombra a los dos actores, que son organizaciones.
     */
    private String compraDeOtroActor(long actorId, Rubro rubro, String municipio, String item, long valor) {
        String actual = jdbc.queryForObject("SELECT nombre FROM actor WHERE id = ?", String.class, actorId);
        return jdbc.queryForList("""
                SELECT a.id, a.item, a.municipio, a.valor, c.nombre, (a.creada_en AT TIME ZONE 'America/Bogota')::date AS dia
                FROM asignacion a JOIN actor c ON c.id = a.actor_id
                WHERE a.rubro_id = ? AND a.actor_id <> ? AND a.estado IN ('aceptada', 'revision')
                  AND a.creada_en > now() - make_interval(days => ?)
                ORDER BY a.id DESC""", rubro.id(), actorId, ventanaDuplicadas).stream()
                .filter(a -> CompraDuplicada.mismoLugar((String) a.get("municipio"), municipio)
                        && CompraDuplicada.parecidos((String) a.get("item"), item))
                .findFirst().map(a -> CompraDuplicada.evidencia(actual, item, municipio, pesos(valor), (String) a.get("nombre"),
                        (String) a.get("item"), (Long) a.get("id"), String.valueOf(a.get("dia")), pesos((Long) a.get("valor")),
                        rubro.nombre(), ventanaDuplicadas)).orElse(null);
    }

    // ponytail: solo contratos sin facturas; liquidar el saldo de uno a medias cuando haga falta.
    @Transactional
    public void anular(long id, String motivo, String rol) {
        movimientos.bloquear();
        String razon = texto(motivo, "el motivo");
        int filas = jdbc.update("""
                UPDATE asignacion a SET estado = 'anulada' WHERE id = ? AND estado = 'aceptada'
                  AND NOT EXISTS (SELECT 1 FROM factura f WHERE f.asignacion_id = a.id AND f.estado IN ('registrada', 'pagada'))
                """, id);
        if (filas == 0) {
            throw new IllegalArgumentException("solo se anula un contrato aceptado y sin facturas");
        }
        movimientos.sellar(rol, "asignación #%d anulada | motivo: %s".formatted(id, razon));
    }

    /** Acepta una asignación que estaba en revisión. Los topes pudieron cambiar: se evalúan otra vez. */
    @Transactional
    public void aceptarRevisada(long id, String rol) {
        movimientos.bloquear();
        Asignacion a = asignacion(id);
        if (a.activa()) {
            // Ya usaba el cupo (por ejemplo, colusión en amarillo): liberar la alerta no la cuenta dos veces.
            return;
        }
        Fallo fallo = "aprobado".equals(proveedor(a.proveedorId()).get("estado"))
                ? evaluar(a.proveedorId(), a.actorId(), buscar(cuadre(), a.rubroId()), a.valor())
                : new Fallo("P1", 0);
        if (fallo != null) {
            throw new ReglaIncumplida(fallo.regla(), mensaje(fallo.regla()), fallo.faltante());
        }
        jdbc.update("UPDATE asignacion SET estado = 'aceptada' WHERE id = ?", id);
        movimientos.sellar(rol, "asignación #%d aceptada tras revisión | valor %d".formatted(id, a.valor()));
    }

    public static String mensaje(String regla) {
        return switch (regla) {
            case "P1" -> "El proveedor no está aprobado";
            case "P2" -> "El proveedor supera su monto máximo";
            case "P3" -> "La comunidad reportó problemas en las entregas de este proveedor: su cupo máximo bajó";
            case "C2" -> "El actor no tiene saldo suficiente en lo que comprometió";
            case "U1", "U2", "U3" -> Fase.mensaje(regla);
            default -> "El rubro no tiene cupo suficiente";
        };
    }

    /** Más de 30 % por encima de la referencia. */
    public static boolean haySobreprecio(long precio, Long referencia) {
        return referencia != null && precio * 10 > referencia * 13;
    }

    private record Fallo(String regla, long faltante) {
    }

    private Fallo evaluar(long proveedorId, long actorId, Rubro rubro, long valor) {
        Long maximo = (Long) proveedor(proveedorId).get("monto_maximo");
        if (maximo != null) {
            long asignado = jdbc.queryForObject(
                    "SELECT COALESCE(sum(valor), 0)::bigint FROM asignacion WHERE proveedor_id = ? AND estado = 'aceptada'",
                    Long.class, proveedorId);
            if (asignado + valor > maximo) {
                return new Fallo("P2", asignado + valor - maximo);
            }
        }
        // P3: lo que contestan las familias y reportan los vecinos recorta el máximo del próximo contrato.
        Long porReputacion = reputacion.maximoSiguiente(proveedorId);
        if (porReputacion != null && valor > porReputacion) {
            return new Fallo("P3", valor - porReputacion);
        }
        long saldoActor = saldoActor(actorId);
        if (valor > saldoActor) {
            return new Fallo("C2", valor - saldoActor);
        }
        long sobra = rubro.tope() - rubro.asignado() - valor;
        return sobra < 0 ? new Fallo("C1", -sobra) : null;
    }

    private Map<String, Object> proveedor(long id) {
        return jdbc.queryForList("SELECT razon_social, ciiu, estado, monto_maximo FROM proveedor WHERE id = ?", id).stream()
                .findFirst().orElseThrow(() -> new IllegalArgumentException("no existe el proveedor " + id));
    }

    /** Se calcula en cada consulta: «tiempo para saber cuánto se ha ejecutado» = inmediato, con cada registro. */
    @Transactional(readOnly = true)
    public MetricaReto metricaReto() {
        return jdbc.queryForObject("""
                WITH f AS (
                    SELECT f.total, f.estado,
                           p.estado = 'aprobado' AND a.rubro_id IS NOT NULL
                             AND COALESCE((SELECT sum(r.cantidad) FROM recibido r WHERE r.factura_id = f.id), 0) >= f.cantidad AS soportes
                    FROM factura f
                    JOIN asignacion a ON a.id = f.asignacion_id AND a.estado = 'aceptada'
                    JOIN proveedor p ON p.id = a.proveedor_id
                    WHERE f.estado IN ('registrada', 'pagada'))
                SELECT COALESCE(sum(total) FILTER (WHERE soportes), 0)::bigint AS con,
                       COALESCE(sum(total), 0)::bigint AS facturado,
                       COALESCE(sum(total) FILTER (WHERE estado = 'pagada'), 0)::bigint AS pagado,
                       COALESCE(sum(total) FILTER (WHERE estado = 'pagada' AND soportes), 0)::bigint AS pagado_con
                FROM f""", (rs, n) -> {
            long facturado = rs.getLong("facturado");
            long con = rs.getLong("con");
            return new MetricaReto(facturado == 0 ? null : Math.round(1000.0 * con / facturado) / 10.0,
                    con, facturado, rs.getLong("pagado"), rs.getLong("pagado_con"), Instant.now());
        });
    }

    @Transactional(readOnly = true)
    public Cuadre cuadre() {
        // Una sola sentencia: total, porcentajes y asignado salen del mismo instante.
        long[] total = {0};
        List<Rubro> rubros = jdbc.query("""
                SELECT r.id, r.nombre, r.porcentaje_pb, r.ciiu, t.total,
                       COALESCE((SELECT sum(a.valor) FROM asignacion a WHERE a.rubro_id = r.id AND a.estado = 'aceptada'), 0) AS asignado,
                       COALESCE((SELECT sum(f.total) FROM factura f JOIN asignacion a ON a.id = f.asignacion_id
                                 WHERE a.rubro_id = r.id AND f.estado IN ('registrada', 'pagada')), 0) AS facturado,
                       COALESCE((SELECT sum(f.total) FROM factura f JOIN asignacion a ON a.id = f.asignacion_id
                                 WHERE a.rubro_id = r.id AND f.estado = 'pagada'), 0) AS pagado
                FROM (SELECT COALESCE(sum(valor), 0)::bigint AS total FROM compromiso WHERE vigente AND verificado) t
                LEFT JOIN rubro r ON true
                ORDER BY r.id
                """, (rs, n) -> {
                    total[0] = rs.getLong("total");
                    int pb = rs.getInt("porcentaje_pb");
                    return new Rubro(rs.getLong("id"), rs.getString("nombre"), pb, rs.getString("ciiu"), Rubro.tope(total[0], pb),
                            rs.getLong("asignado"), rs.getLong("facturado"), rs.getLong("pagado"));
                }).stream().filter(r -> r.nombre() != null).toList();
        int repartido = rubros.stream().mapToInt(Rubro::porcentajePb).sum();
        return new Cuadre(total[0], Rubro.CIEN_POR_CIENTO - repartido, rubros);
    }

    public List<Map<String, Object>> actores() {
        return jdbc.queryForList("""
                SELECT a.id, a.nombre, a.tipo,
                       COALESCE((SELECT sum(c.valor) FROM compromiso c WHERE c.actor_id = a.id AND c.vigente AND c.verificado), 0)::bigint AS comprometido,
                       COALESCE((SELECT sum(s.valor) FROM asignacion s WHERE s.actor_id = a.id AND s.estado = 'aceptada'), 0)::bigint AS asignado
                FROM actor a ORDER BY a.id
                """);
    }

    public List<Map<String, Object>> compromisos() {
        return jdbc.queryForList("SELECT id, actor_id AS \"actorId\", valor, respaldo, vigente, verificado FROM compromiso ORDER BY id DESC");
    }

    public List<Asignacion> asignaciones() {
        return jdbc.query("SELECT * FROM asignacion ORDER BY id DESC LIMIT 500", CupoService::mapear);
    }

    private Asignacion asignacion(long id) {
        return jdbc.queryForObject("SELECT * FROM asignacion WHERE id = ?", CupoService::mapear, id);
    }

    private static Asignacion mapear(java.sql.ResultSet rs, int fila) throws java.sql.SQLException {
        return new Asignacion(rs.getLong("id"), rs.getLong("actor_id"), rs.getLong("rubro_id"),
                rs.getObject("proveedor_id", Long.class), rs.getString("proveedor"), rs.getString("municipio"),
                rs.getString("item"), rs.getString("unidad"), rs.getLong("cantidad"), rs.getLong("precio_unitario"),
                rs.getLong("valor"), rs.getString("acto"), rs.getObject("precio_referencia", Long.class), rs.getString("rol"),
                rs.getString("estado"), rs.getString("regla"), rs.getLong("faltante"));
    }

    private record Compromiso(long actorId, long valor, boolean verificado) {
    }

    private Compromiso compromiso(long id) {
        return jdbc.query("SELECT actor_id, valor, verificado FROM compromiso WHERE id = ? AND vigente",
                (rs, n) -> new Compromiso(rs.getLong("actor_id"), rs.getLong("valor"), rs.getBoolean("verificado")), id)
                .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("no hay un compromiso vigente con ese id"));
    }

    private long total() {
        return jdbc.queryForObject("SELECT COALESCE(sum(valor), 0)::bigint FROM compromiso WHERE vigente AND verificado", Long.class);
    }

    private long saldoActor(long actorId) {
        return jdbc.queryForObject("""
                SELECT COALESCE((SELECT sum(valor) FROM compromiso WHERE actor_id = ? AND vigente AND verificado), 0)::bigint
                     - COALESCE((SELECT sum(valor) FROM asignacion WHERE actor_id = ? AND estado = 'aceptada'), 0)::bigint
                """, Long.class, actorId, actorId);
    }

    private void exigirReserva(int puntosPb) {
        int reserva = cuadre().reservaPb();
        if (puntosPb > reserva) {
            throw new ReglaIncumplida("C3", "la reserva solo tiene %d puntos básicos".formatted(reserva), 0);
        }
    }

    private String cambiarPuntos(Rubro rubro, int nuevo) {
        jdbc.update("UPDATE rubro SET porcentaje_pb = ? WHERE id = ?", nuevo, rubro.id());
        return " | rubro #%d: %d -> %d".formatted(rubro.id(), rubro.porcentajePb(), nuevo);
    }

    /** La base ya impide el nombre idéntico; aquí también «agua» y «Agua». */
    private void exigirLibre(String tabla, String nombre) {
        if (jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM " + ListaBlanca.de(tabla, "actor", "rubro") + " WHERE lower(nombre) = lower(?))", Boolean.class,
                texto(nombre, "el nombre"))) {
            throw new IllegalArgumentException("ya existe un " + tabla + " con ese nombre");
        }
    }

    private void exigirExiste(String tabla, long id) {
        if (!jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM " + ListaBlanca.de(tabla, "actor", "rubro") + " WHERE id = ?)", Boolean.class, id)) {
            throw new IllegalArgumentException("no existe el " + tabla + " " + id);
        }
    }

    private static Rubro buscar(Cuadre cuadre, long id) {
        return cuadre.rubros().stream().filter(r -> r.id() == id).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no existe el rubro " + id));
    }
}
