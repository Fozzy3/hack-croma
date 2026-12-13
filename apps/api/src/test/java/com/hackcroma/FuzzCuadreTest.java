package com.hackcroma;

import static org.assertj.core.api.Assertions.assertThat;

import com.hackcroma.alertas.application.AlertaService;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.cupo.domain.Cuadre;
import com.hackcroma.cupo.domain.ReglaIncumplida;
import com.hackcroma.cupo.domain.Rubro;
import com.hackcroma.cupo.domain.SolicitudAsignacion;
import com.hackcroma.facturas.application.FacturaService;
import com.hackcroma.facturas.domain.Factura;
import com.hackcroma.facturas.domain.SolicitudFactura;
import com.hackcroma.facturas.domain.SolicitudRecibido;
import com.hackcroma.llamadas.application.LlamadaService;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.server.ResponseStatusException;

/**
 * Prueba de propiedades: miles de operaciones al azar contra los servicios y la base reales, y después de cada una
 * se revisan las invariantes del dinero. Si algo falla, el mensaje trae la semilla y las últimas operaciones.
 *
 * Por defecto corre 1.000 operaciones (la suite normal sigue rápida). Para la corrida larga:
 * {@code mvn test -Dtest=FuzzCuadreTest -Dfuzz.n=10000}; para repetir una corrida, {@code -Dfuzz.seed=<semilla>}.
 *
 * Invariantes:
 * <ol>
 *   <li>I1 Ningún actor asigna más de lo que tiene comprometido y verificado (saldo nunca negativo).</li>
 *   <li>I2 Ningún rubro pasa su tope por una asignación nueva. Solo un retiro de compromisos puede dejarlo excedido
 *       (C5, lo ya asignado se respeta) y, mientras esté excedido, su asignado no crece.</li>
 *   <li>I3 Los puntos repartidos van de 0 a 10.000 y ningún rubro queda negativo.</li>
 *   <li>I4 Por contrato: facturado (registrada + pagada) ≤ valor del contrato; por rubro: pagado ≤ facturado ≤ asignado.</li>
 *   <li>I5 Solo se paga una factura de un contrato aceptado, con el recibido completo y llamada hecha.</li>
 *   <li>I6 Cero pesos fugados: lo comprometido, lo asignado y lo pagado cuadran con un modelo llevado aparte, y la suma
 *       por actor, por rubro y por contrato da lo mismo.</li>
 *   <li>I7 Una operación rechazada no deja bloque en la cadena; la cadena verifica (hash y huella del estado).</li>
 * </ol>
 */
class FuzzCuadreTest extends BaseDePrueba {

    private static final LocalDate DIA = LocalDate.of(2026, 9, 1);
    private static final String[] ROLES = {"coordinador", "ordenador"};
    private static final String[] ITEMS = {"Agua en bloque", "Carpas familiares", "Mercados", "Kits de aseo", "Horas de retroexcavadora"};
    private static final String[] MUNICIPIOS = {"Pereira, Risaralda", "Armenia, Quindío", "Calarcá, Quindío", "Manizales, Caldas"};

    /** Factura con el recibido completo y sin alertas abiertas. */
    private static final String LISTA = """
             AND f.cantidad <= COALESCE((SELECT sum(r.cantidad) FROM recibido r WHERE r.factura_id = f.id), 0)
             AND NOT EXISTS (SELECT 1 FROM alerta l WHERE l.factura_id = f.id AND l.estado = 'abierta')""";

    @Autowired
    private FacturaService facturas;

    @Autowired
    private AlertaService alertas;

    @Autowired
    private LedgerService ledger;

    @Autowired
    private LlamadaService llamadas;

    private Random azar;
    private final List<Long> actores = new ArrayList<>();
    private final List<Long> proveedoresIds = new ArrayList<>();
    private final Map<Long, String> nits = new HashMap<>();
    private final Deque<String> historia = new ArrayDeque<>();
    private final Map<String, Integer> conteo = new TreeMap<>();
    private final Map<Long, Long> asignadoAntes = new HashMap<>();
    private int cufes;
    private boolean huboRetiro;
    private long semilla;

    // El modelo aparte: lo que debería decir la base si nada se pierde ni aparece.
    private long esperadoComprometido;
    private long esperadoPagado;

    @Test
    void milesDeOperacionesAlAzarNoRompenElCuadre() {
        int n = Integer.getInteger("fuzz.n", 1_000);
        semilla = Long.getLong("fuzz.seed", System.nanoTime());
        System.out.printf("[fuzz] semilla=%d operaciones=%d (repetir con -Dfuzz.seed=%d -Dfuzz.n=%d)%n", semilla, n, semilla, n);
        azar = new Random(semilla);
        preparar();

        long inicio = System.nanoTime();
        for (int i = 1; i <= n; i++) {
            operar(i);
            revisar(i);
            if (i % 250 == 0 || i == n) {
                exigir(ledger.verify().valid(), i, "I7 la cadena verifica");
            }
        }
        long ms = (System.nanoTime() - inicio) / 1_000_000;
        System.out.printf("[fuzz] OK semilla=%d operaciones=%d en %d ms; bloques=%d; por tipo=%s%n", semilla, n, ms,
                ledger.chain().size(), conteo);
    }

    // ------------------------------------------------------------------ escenario

    private void preparar() {
        actores.add(estado);
        nits.put(proveedor, "999000001");
        proveedoresIds.add(proveedor);
        esperadoComprometido = cupo.cuadre().total();
        for (String[] a : new String[][] {{"ONG Fuzz", "ong"}, {"Cooperante Fuzz", "cooperante"}}) {
            long id = cupo.crearActor(a[0], a[1], ROL);
            actores.add(id);
            comprometer(id, 300);
            esperadoComprometido += 300 * M;
        }
        cupo.crearRubro("Maquinaria", 500, "", ROL);
        for (int i = 2; i <= 4; i++) {
            String nit = "99900000" + i;
            long id = proveedores.inscribir(solicitud(nit, "Carrera " + i), ROL).id();
            proveedoresIds.add(id);
            nits.put(id, nit);
        }
        // Uno en revisión (misma dirección) y uno tardío, con monto máximo: así P1 y P2 también salen.
        long vecino = proveedores.inscribir(solicitud("999000005", "Calle 1"), ROL).id();
        proveedoresIds.add(vecino);
        nits.put(vecino, "999000005");
        jdbc.update("UPDATE emergencia SET fecha_corte = '2000-01-01', maximo_tardio = ?", 150 * M);
        long tardio = proveedores.inscribir(solicitud("999000006", "Carrera 6"), ROL).id();
        jdbc.update("UPDATE emergencia SET fecha_corte = '2999-12-31'");
        proveedoresIds.add(tardio);
        nits.put(tardio, "999000006");
    }

    // ------------------------------------------------------------------ operaciones

    private void operar(int paso) {
        int dado = azar.nextInt(100);
        String tipo;
        Runnable op;
        if (dado < 6) {
            tipo = "comprometer";
            op = this::comprometerAlAzar;
        } else if (dado < 10) {
            tipo = "verificar";
            op = this::verificarAlAzar;
        } else if (dado < 14) {
            tipo = "retirar";
            op = this::retirarAlAzar;
        } else if (dado < 20) {
            tipo = "moverPuntos";
            op = this::moverAlAzar;
        } else if (dado < 42) {
            tipo = "asignar";
            op = this::asignarAlAzar;
        } else if (dado < 46) {
            tipo = "anular";
            op = this::anularAlAzar;
        } else if (dado < 54) {
            tipo = "resolverAlerta";
            op = this::resolverAlAzar;
        } else if (dado < 70) {
            tipo = "facturar";
            op = this::facturarAlAzar;
        } else if (dado < 82) {
            tipo = "recibir";
            op = this::recibirAlAzar;
        } else if (dado < 90) {
            tipo = "llamar";
            op = this::llamarAlAzar;
        } else if (dado < 99) {
            tipo = "pagar";
            op = this::pagarAlAzar;
        } else {
            tipo = "crearRubro";
            op = () -> cupo.crearRubro("Rubro " + paso, azar.nextInt(300), azar.nextBoolean() ? "" : "36,42", ROL);
        }
        int bloques = bloques();
        String resultado;
        try {
            op.run();
            resultado = "ok";
        } catch (IllegalArgumentException | ReglaIncumplida | ResponseStatusException | SinCandidato e) {
            resultado = "rechazada: " + e.getMessage();
            exigir(bloques() == bloques, paso, "I7 una operación rechazada no deja bloque (" + tipo + ")");
        } catch (RuntimeException e) {
            recordar(paso, tipo, "EXCEPCIÓN " + e);
            throw new AssertionError(contexto(paso, "excepción inesperada en " + tipo + ": " + e), e);
        }
        conteo.merge(tipo + (resultado.equals("ok") ? "" : "✗"), 1, Integer::sum);
        recordar(paso, tipo, resultado);
    }

    /** Cuando no hay sobre qué operar (por ejemplo, ninguna factura para pagar). */
    private static final class SinCandidato extends RuntimeException {
        SinCandidato() {
            super("sin candidato", null, false, false);
        }
    }

    private void comprometerAlAzar() {
        long actor = uno(actores);
        long valor = (1 + azar.nextInt(200)) * M;
        long id = cupo.comprometer(actor, valor, "CDP fuzz", ROL);
        if (azar.nextInt(3) > 0) {
            cupo.verificar(id, ROL);
            esperadoComprometido += valor;
        }
    }

    private void verificarAlAzar() {
        Map<String, Object> c = unaFila("SELECT id, valor FROM compromiso WHERE vigente AND NOT verificado");
        // A veces lo intenta quien no puede: debe rechazarse sin dejar rastro.
        String rol = azar.nextInt(8) == 0 ? "ordenador" : ROL;
        cupo.verificar((Long) c.get("id"), rol);
        esperadoComprometido += (Long) c.get("valor");
    }

    private void retirarAlAzar() {
        Map<String, Object> c = unaFila("SELECT id, valor, verificado FROM compromiso WHERE vigente");
        long valor = (Long) c.get("valor");
        Long retira = azar.nextBoolean() ? null : 1 + (long) (azar.nextDouble() * valor);
        cupo.retirar((Long) c.get("id"), retira, "Retiro fuzz", ROL);
        if ((Boolean) c.get("verificado")) {
            esperadoComprometido -= retira == null ? valor : retira;
            huboRetiro = true;
        }
    }

    private void moverAlAzar() {
        List<Long> rubros = new ArrayList<>(cupo.cuadre().rubros().stream().map(Rubro::id).toList());
        rubros.add(null);
        Long origen = rubros.get(azar.nextInt(rubros.size()));
        Long destino = rubros.get(azar.nextInt(rubros.size()));
        cupo.moverPuntos(origen, destino, 1 + azar.nextInt(azar.nextBoolean() ? 200 : 3000), "Ajuste fuzz", ROL);
    }

    private void asignarAlAzar() {
        List<Rubro> rubros = cupo.cuadre().rubros();
        long rubro = rubros.get(azar.nextInt(rubros.size())).id();
        long[] precios = {M / 2, M, M + M / 5, 2 * M};
        String rol = azar.nextInt(15) == 0 ? "supervisor" : ROLES[azar.nextInt(ROLES.length)];
        cupo.asignar(new SolicitudAsignacion(uno(actores), rubro, uno(proveedoresIds), MUNICIPIOS[azar.nextInt(MUNICIPIOS.length)],
                ITEMS[azar.nextInt(ITEMS.length)], "unidad", 1 + azar.nextInt(azar.nextBoolean() ? 20 : 150),
                precios[azar.nextInt(precios.length)], "Resolución fuzz"), rol);
    }

    private void anularAlAzar() {
        cupo.anular((Long) unaFila("SELECT id FROM asignacion WHERE estado = 'aceptada'").get("id"), "Anulación fuzz", ROL);
    }

    private void resolverAlAzar() {
        long alerta = (Long) unaFila("SELECT id FROM alerta WHERE estado = 'abierta'").get("id");
        // Más liberaciones que confirmaciones, como en la vida real; a veces sin el rol correcto.
        String rol = azar.nextInt(10) == 0 ? ROL : "supervisor";
        alertas.resolver(alerta, azar.nextInt(4) > 0, "Decisión fuzz", rol);
    }

    private void facturarAlAzar() {
        Map<String, Object> a = unaFila("""
                SELECT a.id, a.proveedor_id, a.cantidad, a.precio_unitario,
                       a.valor - COALESCE((SELECT sum(total) FROM factura f WHERE f.asignacion_id = a.id
                                           AND f.estado IN ('registrada', 'pagada')), 0) AS queda
                FROM asignacion a WHERE a.estado = 'aceptada'""");
        long precio = (Long) a.get("precio_unitario");
        long queda = ((Number) a.get("queda")).longValue();
        // A veces se pasa de lo que queda (F2), a veces cobra más caro (alerta de sobreprecio).
        long cantidad = Math.max(1, azar.nextInt(4) == 0 ? (Long) a.get("cantidad") : queda / precio / (1 + azar.nextInt(3)));
        long unitario = azar.nextInt(6) == 0 ? precio + 1 : precio;
        String nit = azar.nextInt(20) == 0 ? "999000099" : nits.get((Long) a.get("proveedor_id"));
        int sorteo = azar.nextInt(30);
        String cufe = sorteo == 0 && cufes > 0 ? cufe(1 + azar.nextInt(cufes)) // repetido: F1
                : sorteo == 1 ? "a".repeat(92) + "0000" // no existe: F6
                : cufe(++cufes);
        LocalDate fecha = azar.nextInt(25) == 0 ? LocalDate.of(2019, 1, 1) : DIA.plusDays(azar.nextInt(60));
        facturas.registrar(new SolicitudFactura((Long) a.get("id"), nit, "F-" + azar.nextInt(100_000), cufe, fecha, cantidad,
                unitario, null, null), ROL);
    }

    private void recibirAlAzar() {
        Map<String, Object> f = unaFila("""
                SELECT f.id, f.cantidad - COALESCE((SELECT sum(r.cantidad) FROM recibido r WHERE r.factura_id = f.id), 0) AS falta,
                       a.rol FROM factura f JOIN asignacion a ON a.id = f.asignacion_id
                WHERE f.estado = 'registrada' AND f.cantidad > COALESCE((SELECT sum(r.cantidad) FROM recibido r WHERE r.factura_id = f.id), 0)""");
        long falta = ((Number) f.get("falta")).longValue();
        long cantidad = azar.nextInt(3) == 0 ? 1 + (long) (azar.nextDouble() * falta) : falta;
        // Casi siempre otro rol; a veces el mismo que pidió el gasto (F4).
        String rol = azar.nextInt(10) == 0 ? (String) f.get("rol") : "coordinador".equals(f.get("rol")) ? "ordenador" : "coordinador";
        facturas.recibir((Long) f.get("id"), new SolicitudRecibido("Bodega municipal", DIA, cantidad, "Remisión fuzz"), rol);
    }

    private void llamarAlAzar() {
        // Casi siempre una que ya cumple (recibido completo y sin alertas abiertas); a veces cualquiera.
        long factura = (Long) unaFila("""
                SELECT f.id FROM factura f WHERE f.estado = 'registrada' AND NOT EXISTS (SELECT 1 FROM llamada l WHERE l.factura_id = f.id)"""
                + (azar.nextInt(5) == 0 ? "" : LISTA)).get("id");
        llamadas.lanzar(factura, ROL);
        llamadas.entrante().ifPresent(l -> llamadas.responder(l.id(), azar.nextInt(8) == 0 ? "no" : "si"));
    }

    private void pagarAlAzar() {
        long id = (Long) unaFila("SELECT f.id FROM factura f WHERE f.estado = 'registrada'"
                + (azar.nextInt(5) == 0 ? "" : LISTA + " AND EXISTS (SELECT 1 FROM llamada l WHERE l.factura_id = f.id)")).get("id");
        Factura pagada = facturas.pagar(id, ROL);
        esperadoPagado += pagada.total();
    }

    // ------------------------------------------------------------------ invariantes

    private void revisar(int paso) {
        Cuadre cuadre = cupo.cuadre();
        exigir(cuadre.total() == esperadoComprometido, paso,
                "I6 comprometido verificado %d ≠ modelo %d".formatted(cuadre.total(), esperadoComprometido));
        exigir(cuadre.reservaPb() >= 0 && cuadre.reservaPb() <= Rubro.CIEN_POR_CIENTO, paso, "I3 reserva " + cuadre.reservaPb());

        long asignadoRubros = 0;
        long pagadoRubros = 0;
        for (Rubro r : cuadre.rubros()) {
            exigir(r.porcentajePb() >= 0, paso, "I3 rubro #%d con puntos negativos".formatted(r.id()));
            exigir(r.pagado() <= r.facturado() && r.facturado() <= r.asignado(), paso,
                    "I4 rubro #%d: pagado %d, facturado %d, asignado %d".formatted(r.id(), r.pagado(), r.facturado(), r.asignado()));
            long antes = asignadoAntes.getOrDefault(r.id(), 0L);
            if (r.asignado() > r.tope()) {
                exigir(huboRetiro, paso, "I2 rubro #%d asignado %d > tope %d sin ningún retiro".formatted(r.id(), r.asignado(), r.tope()));
                exigir(r.asignado() <= antes, paso, "I2 rubro #%d excedido y su asignado creció de %d a %d (tope %d)"
                        .formatted(r.id(), antes, r.asignado(), r.tope()));
            }
            asignadoAntes.put(r.id(), r.asignado());
            asignadoRubros += r.asignado();
            pagadoRubros += r.pagado();
        }
        exigir(pagadoRubros == esperadoPagado, paso, "I6 pagado %d ≠ modelo %d".formatted(pagadoRubros, esperadoPagado));

        // Una sola consulta para lo que no muestra el cuadre.
        Map<String, Object> v = jdbc.queryForMap("""
                SELECT
                  (SELECT count(*) FROM actor a WHERE
                     COALESCE((SELECT sum(valor) FROM asignacion s WHERE s.actor_id = a.id AND s.estado = 'aceptada'), 0)
                   > COALESCE((SELECT sum(valor) FROM compromiso c WHERE c.actor_id = a.id AND c.vigente AND c.verificado), 0)) AS actores_negativos,
                  (SELECT COALESCE(sum(valor), 0) FROM asignacion WHERE estado = 'aceptada') AS asignado,
                  (SELECT count(*) FROM asignacion a WHERE a.valor < COALESCE((SELECT sum(total) FROM factura f
                     WHERE f.asignacion_id = a.id AND f.estado IN ('registrada', 'pagada')), 0)) AS contratos_sobrefacturados,
                  (SELECT count(*) FROM factura f JOIN asignacion a ON a.id = f.asignacion_id
                     WHERE f.estado IN ('registrada', 'pagada') AND a.estado <> 'aceptada') AS facturas_huerfanas,
                  (SELECT count(*) FROM factura f WHERE f.estado = 'pagada' AND (
                     f.cantidad > COALESCE((SELECT sum(r.cantidad) FROM recibido r WHERE r.factura_id = f.id), 0)
                     OR NOT EXISTS (SELECT 1 FROM llamada l WHERE l.factura_id = f.id)
                     OR EXISTS (SELECT 1 FROM alerta l WHERE l.factura_id = f.id AND l.estado <> 'liberada'))) AS pagos_sin_requisitos,
                  (SELECT count(*) FROM compromiso WHERE valor <= 0) AS compromisos_no_positivos,
                  (SELECT count(*) FROM proveedor p WHERE p.monto_maximo IS NOT NULL AND p.monto_maximo <
                     COALESCE((SELECT sum(valor) FROM asignacion a WHERE a.proveedor_id = p.id AND a.estado = 'aceptada'), 0)) AS proveedores_excedidos
                """);
        exigir(cero(v, "actores_negativos"), paso, "I1 algún actor tiene saldo negativo");
        exigir(((Number) v.get("asignado")).longValue() == asignadoRubros, paso,
                "I6 asignado por contrato %s ≠ por rubro %d".formatted(v.get("asignado"), asignadoRubros));
        exigir(cero(v, "contratos_sobrefacturados"), paso, "I4 algún contrato tiene más facturado que su valor");
        exigir(cero(v, "facturas_huerfanas"), paso, "I5 factura vigente sobre un contrato no aceptado");
        exigir(cero(v, "pagos_sin_requisitos"), paso, "I5 factura pagada sin recibido completo, sin llamada o con alerta no liberada");
        exigir(cero(v, "compromisos_no_positivos"), paso, "I1 compromiso con valor ≤ 0");
        exigir(cero(v, "proveedores_excedidos"), paso, "P2 proveedor por encima de su monto máximo");
        long porActor = cupo.actores().stream().mapToLong(a -> ((Number) a.get("asignado")).longValue()).sum();
        exigir(porActor == asignadoRubros, paso, "I6 asignado por actor %d ≠ por rubro %d".formatted(porActor, asignadoRubros));
    }

    // ------------------------------------------------------------------ utilidades

    private static boolean cero(Map<String, Object> fila, String columna) {
        return ((Number) fila.get(columna)).longValue() == 0;
    }

    private void exigir(boolean condicion, int paso, String invariante) {
        if (!condicion) {
            throw new AssertionError(contexto(paso, "invariante rota: " + invariante));
        }
    }

    private String contexto(int paso, String problema) {
        return "%s%n  semilla=%d paso=%d (repetir: -Dfuzz.seed=%d -Dfuzz.n=%d)%n  últimas operaciones:%n    %s".formatted(problema,
                semilla, paso, semilla, paso, String.join("\n    ", historia));
    }

    private void recordar(int paso, String tipo, String resultado) {
        historia.addLast("#%d %s -> %s".formatted(paso, tipo, resultado.length() > 140 ? resultado.substring(0, 140) : resultado));
        if (historia.size() > 15) {
            historia.removeFirst();
        }
    }

    private Map<String, Object> unaFila(String sql) {
        List<Map<String, Object>> filas = jdbc.queryForList(sql + " ORDER BY 1");
        if (filas.isEmpty()) {
            throw new SinCandidato();
        }
        return filas.get(azar.nextInt(filas.size()));
    }

    private long uno(List<Long> lista) {
        return lista.get(azar.nextInt(lista.size()));
    }

    private int bloques() {
        return jdbc.queryForObject("SELECT count(*) FROM ledger_entries", Integer.class);
    }

    private static String cufe(int n) {
        // Nunca termina en 0000/ffff/e037/e031: eso lo decide la DIAN simulada aparte.
        return "%092x".formatted(n) + "abcd";
    }
}
