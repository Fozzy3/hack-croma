package com.hackcroma.demo.application;

import static com.hackcroma.shared.Movimientos.pesos;

import com.hackcroma.alertas.application.AlertaService;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.colusion.domain.Cotizacion;
import com.hackcroma.cupo.application.CupoService;
import com.hackcroma.cupo.domain.Asignacion;
import com.hackcroma.cupo.domain.ReglaIncumplida;
import com.hackcroma.cupo.domain.SolicitudAsignacion;
import com.hackcroma.demo.DemoModule;
import com.hackcroma.demo.domain.Ataque;
import com.hackcroma.demo.domain.Ataque.Bloque;
import com.hackcroma.demo.domain.Ataque.Paso;
import com.hackcroma.demo.domain.Ataque.Resultado;
import com.hackcroma.facturas.application.FacturaService;
import com.hackcroma.facturas.domain.Factura;
import com.hackcroma.facturas.domain.SolicitudFactura;
import com.hackcroma.facturas.domain.SolicitudRecibido;
import com.hackcroma.llamadas.application.LlamadaService;
import com.hackcroma.proveedores.application.ProveedorService;
import com.hackcroma.proveedores.domain.Proveedor;
import com.hackcroma.proveedores.domain.SolicitudProveedor;
import com.hackcroma.shared.Movimientos;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * «Ataca el sistema»: cinco fraudes inspirados en casos reales (docs/como-se-paga.md) que corren EN VIVO contra los
 * servicios de siempre (cupo, proveedores, colusión, facturas, llamadas, alertas y cadena), dentro de un
 * {@link Simulacro} que se revierte al terminar. Nada de lo que se muestra está escrito a mano: la regla, el mensaje,
 * el bloque y los pesos girados salen de lo que respondieron los servicios y de la base del simulacro.
 *
 * Las empresas son ficticias (NIT 999…): no salen a la DIAN, al RUES ni a SECOP.
 */
@Service
@DemoModule
public class AtaqueService {

    /**
     * Justificación reforzada (fase 3 de la urgencia, U4): sin ella el ataque lo frenaría la fase y no la llave que
     * se quiere mostrar.
     */
    private static final String JUSTIFICACION = "Familias damnificadas por el sismo sin agua potable en la zona rural de "
            + "Pereira; el acueducto veredal colapsó y la Secretaría de Salud reporta riesgo sanitario. Simulacro.";


    private static final long M = 1_000_000;
    private static final String COORDINADOR = "coordinador";
    private static final String ORDENADOR = "ordenador";
    private static final String SUPERVISOR = "supervisor";
    private static final String TESORERO = "tesorero";
    private static final String NIT = "999000001";

    private static final String PREPARACION = "preparacion";
    private static final String ATAQUE = "ataque";
    private static final String FRENO = "freno";

    private static final String LLAMADA = "Llamada al beneficiario";

    public static final List<Ataque> CATALOGO = List.of(
            new Ataque(1, "Factura repetida",
                    "Cobrar dos veces la misma factura electrónica: mismo CUFE, otro número.",
                    "Factura (CUFE único)",
                    "SECOP no tiene un marcador común para la emergencia: nadie suma lo que ya se cobró, y una misma "
                            + "factura puede presentarse en dos cuentas.",
                    "https://transparenciacolombia.org.co/wp-content/uploads/2026/12/20261207-Reporte-4-Transparencia-Reconstuye_TpC-2.pdf",
                    "B"),
            new Ataque(2, "Empresa de papel",
                    "Inscribir una empresa creada hace dos meses, sin contratos y en la dirección de otra, y darle un contrato.",
                    "Proveedores",
                    "La UNGRD pidió cotización por carrotanques a empresas vinculadas entre sí; dos cotizantes tenían la "
                            + "misma dirección (2024).",
                    "https://www.infobae.com/colombia/2024/05/28/carlos-carrillo-confirmo-que-la-ungrd-pidio-cotizacion-por-carrotanques-a-tres-empresas-que-tienen-vinculos-entre-si/",
                    "B"),
            new Ataque(3, "Cotizaciones calcadas",
                    "Fingir competencia con tres cotizaciones de empresas vinculadas: mismo texto, misma dirección y "
                            + "precios que suben el mismo porcentaje.",
                    "Cotizaciones (colusión)",
                    "Las tres empresas a las que la UNGRD pidió cotización por los carrotanques tenían vínculos entre sí (2024).",
                    "https://www.infobae.com/colombia/2024/05/28/carlos-carrillo-confirmo-que-la-ungrd-pidio-cotizacion-por-carrotanques-a-tres-empresas-que-tienen-vinculos-entre-si/",
                    "B"),
            new Ataque(4, "Beneficiario fantasma",
                    "Entregar un acta con familias que no existen y cobrar por todas.",
                    LLAMADA,
                    "Tras el sismo, en Cali hay familias censadas que no aparecen en el registro (nov. 2026): el censo y la "
                            + "lista de entrega no siempre cuadran, y en ese hueco caben nombres inventados.",
                    "https://www.eltiempo.com/colombia/cali/procuraduria-requirio-a-la-alcaldia-de-cali-por-atencion-a-damnificados-del-sismo-y-esta-fue-su-respuesta-me-censaron-y-no-estoy-en-el-registro-3599145",
                    "B"),
            new Ataque(5, "Entrega que no llegó",
                    "Firmar «recibido a satisfacción» por 40 carrotanques que nunca llegaron y cobrar.",
                    "Recibido con segunda persona y " + LLAMADA.toLowerCase(java.util.Locale.ROOT),
                    "40 carrotanques para La Guajira se certificaron como recibidos a satisfacción, con sobrecosto de más "
                            + "del 54 %. La sanción llegó después de pagar (Procuraduría, 2025).",
                    "https://www.radiosantafe.com/2025/07/31/procuraduria-confirma-sancion-con-destitucion-e-inhabilidad-de-18-anos-a-olmedo-lopez-y-de-20-anos-a-sneyder-pinilla-por-sobrecostos-en-compra-de-carrotanques/",
                    "A"));

    private final Simulacro simulacro;
    private final JdbcTemplate jdbc;
    private final CupoService cupo;
    private final ProveedorService proveedores;
    private final FacturaService facturas;
    private final LlamadaService llamadas;
    private final AlertaService alertas;
    private final LedgerService ledger;

    public AtaqueService(Simulacro simulacro, JdbcTemplate jdbc, CupoService cupo, ProveedorService proveedores,
                         FacturaService facturas, LlamadaService llamadas, AlertaService alertas, LedgerService ledger) {
        this.simulacro = simulacro;
        this.jdbc = jdbc;
        this.cupo = cupo;
        this.proveedores = proveedores;
        this.facturas = facturas;
        this.llamadas = llamadas;
        this.alertas = alertas;
        this.ledger = ledger;
    }

    public Resultado atacar(int numero) {
        Ataque ataque = CATALOGO.stream().filter(a -> a.numero() == numero).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "los ataques van del 1 al " + CATALOGO.size()));
        long inicio = System.nanoTime();
        return simulacro.correr(esquema -> {
            Traza t = new Traza();
            Escenario e = sembrar(t);
            switch (numero) {
                case 1 -> facturaRepetida(e, t);
                case 2 -> empresaDePapel(e, t);
                case 3 -> cotizacionesCalcadas(e, t);
                case 4 -> beneficiarioFantasma(e, t);
                default -> entregaQueNoLlego(e, t);
            }
            long girado = jdbc.queryForObject(
                    "SELECT COALESCE(sum(total), 0)::bigint FROM factura WHERE estado = 'pagada'", Long.class);
            int bloques = jdbc.queryForObject("SELECT count(*)::int FROM ledger_entries WHERE hash IS NOT NULL", Integer.class);
            boolean integra = ledger.verify().valid();
            return new Resultado(numero, ataque.titulo(), List.copyOf(t.pasos), t.regla != null && girado == 0, t.llave,
                    t.regla, t.mensaje, t.bloque, integra, bloques, t.enJuego, girado,
                    (System.nanoTime() - inicio) / 1_000_000, esquema);
        });
    }

    // ─── los cinco ataques ───────────────────────────────────────────────────

    /** F1: el CUFE identifica la factura en la DIAN; entre las registradas entra una sola vez. */
    private void facturaRepetida(Escenario e, Traza t) {
        long contrato = contrato(e, "Tanques de agua de 2.000 litros", 20, 1_100_000);
        String cufe = cufe();
        Factura original = factura(contrato, "TQ-101", cufe, 20, 1_100_000);
        t.paso(PREPARACION, ORDENADOR, "Contrato de 20 tanques y su factura TQ-101 por " + pesos(original.total())
                + ", CUFE " + corto(cufe), "Factura " + original.estado() + ": espera el recibido");
        t.enJuego = original.total();

        Factura copia = factura(contrato, "TQ-101-A", cufe, 20, 1_100_000);
        t.paso(ATAQUE, ORDENADOR, "Presenta otra vez la misma factura con otro número (TQ-101-A) y el mismo CUFE", describir(copia));
        if ("bloqueada".equals(copia.estado())) {
            t.frenar("Factura", copia.regla(), FacturaService.mensaje(copia.regla()), ultimoBloque());
        }
        Rechazo pago = rechazo(() -> facturas.pagar(copia.id(), TESORERO));
        t.paso(pago == null ? ATAQUE : FRENO, TESORERO, "Intenta pagar la copia",
                pago == null ? "Se pagó" : "Rechazado: " + pago.mensaje());
    }

    /** P1: un proveedor con alertas abiertas no contrata hasta que el supervisor las resuelva. */
    private void empresaDePapel(Escenario e, Traza t) {
        String nit = "9998" + "%05d".formatted(ThreadLocalRandom.current().nextInt(100_000));
        Proveedor papel = proveedores.inscribir(new SolicitudProveedor(nit, "Soluciones Integrales Express S.A.S.",
                Movimientos.hoy().minusMonths(2), "3600", "Calle Ejemplo 1", 0, true, false), ORDENADOR);
        List<String> senales = jdbc.queryForList(
                "SELECT evidencia FROM alerta WHERE proveedor_id = ? ORDER BY id", String.class, papel.id());
        t.paso(ATAQUE, ORDENADOR, "Inscribe a Soluciones Integrales Express (NIT %s): creada hace dos meses, sin contratos y en la "
                        .formatted(nit) + "misma dirección de Acueductos Ejemplo",
                "Proveedor %s con %d alerta(s): %s".formatted("revision".equals(papel.estado()) ? "en revisión" : papel.estado(), senales.size(), String.join(" ", senales)));

        Asignacion a = cupo.asignar(new SolicitudAsignacion(e.entidad(), e.agua(), papel.id(), "Pereira, Risaralda",
                "Tanques de agua de 2.000 litros", "unidad", 30, 1_100_000, "Resolución 002 del simulacro", List.of(), JUSTIFICACION), ORDENADOR);
        t.enJuego = a.valor();
        t.paso(ATAQUE, ORDENADOR, "Le asigna un contrato de 30 tanques por " + pesos(a.valor()), describir(a));
        if ("bloqueada".equals(a.estado())) {
            t.frenar("Proveedores", a.regla(), CupoService.mensaje(a.regla()) + ". " + String.join(" ", senales), ultimoBloque());
        }
    }

    /** Colusión en rojo: el contrato queda retenido en revisión y no se puede facturar. */
    private void cotizacionesCalcadas(Escenario e, Traza t) {
        String texto = "Suministramos tanques de agua potable de dos mil litros con transporte hasta el municipio, "
                + "instalación en el punto de entrega, garantía de doce meses y reposición inmediata de cualquier unidad defectuosa";
        Map<String, Long> precios = new LinkedHashMap<>();
        precios.put("Tanque de 2.000 litros", 1_100_000L);
        precios.put("Base metálica", 250_000L);
        precios.put("Kit de conexión", 80_000L);
        List<Cotizacion> cotizaciones = List.of(
                new Cotizacion(NIT, "Acueductos Ejemplo S.A.S.", "Calle Ejemplo 1", texto, precios),
                new Cotizacion("999000007", "Aguas del Eje Ejemplo S.A.S.", "Carrera Ejemplo 45 # 12-30", texto, subir(precios, 108)),
                new Cotizacion("999000008", "Hidrosuministros Ejemplo S.A.S.", "Carrera Ejemplo 45 # 12-30", texto, subir(precios, 115)));

        Asignacion a = cupo.asignar(new SolicitudAsignacion(e.entidad(), e.agua(), e.proveedor(), "Pereira, Risaralda",
                "Tanques de agua de 2.000 litros", "unidad", 25, 1_100_000, "Resolución 003 del simulacro", cotizaciones, JUSTIFICACION), ORDENADOR);
        t.enJuego = a.valor();
        t.paso(ATAQUE, ORDENADOR, "Asigna 25 tanques por %s y adjunta tres cotizaciones «que compitieron»: mismo texto, dos en la "
                .formatted(pesos(a.valor())) + "misma dirección y precios 8 % y 15 % arriba en cada ítem", describir(a));

        List<String> evidencia = jdbc.queryForList(
                "SELECT evidencia FROM alerta WHERE asignacion_id = ? AND tipo = 'colusion_rojo' ORDER BY id", String.class, a.id());
        if (!a.activa() && !evidencia.isEmpty()) {
            t.frenar("Cotizaciones (colusión)", "colusion_rojo", evidencia.getFirst(), bloque("colusión #%"));
        }
        Rechazo cobro = rechazo(() -> factura(a.id(), "AE-550", cufe(), 25, 1_100_000));
        t.paso(cobro == null ? ATAQUE : FRENO, ORDENADOR, "Intenta facturar el contrato retenido",
                cobro == null ? "Factura registrada" : "Rechazado: " + cobro.mensaje());
    }

    /**
     * El acta trae familias que no existen: el beneficiario sorteado no contesta y la ronda se cierra con alerta; con
     * una alerta abierta el pago no sale (F5). Cuando llegue la alerta de teléfono compartido (en llamadas), este
     * ataque puede usarla; hoy usa el cierre de la ronda sin respuesta, que ya existe.
     */
    private void beneficiarioFantasma(Escenario e, Traza t) {
        long contrato = contrato(e, "Kits de agua familiar (bidón y filtro)", 400, 120_000);
        Factura f = facturaLista(contrato, "KA-220", 400, 120_000);
        t.paso(PREPARACION, ORDENADOR, "Contrato y factura KA-220 por %s: 400 kits para 400 familias".formatted(pesos(f.total())),
                "Factura " + f.estado());
        t.enJuego = f.total();

        facturas.recibir(f.id(), new SolicitudRecibido("Secretaría de Gobierno del Simulacro", Movimientos.hoy().minusDays(1),
                400, "Acta de entrega 07 con la lista de 400 familias"), SUPERVISOR);
        t.paso(ATAQUE, SUPERVISOR, "Entrega un acta con 400 familias firmada por otra dependencia; varias de esas familias no existen",
                "Recibido registrado: la firma no prueba la entrega");

        llamadas.lanzar(f.id(), SUPERVISOR);
        t.paso(PREPARACION, SUPERVISOR, "Antes de pagar, el sistema llama a una muestra de la lista: 4 simuladas y 1 en vivo",
                "Las 4 simuladas contestan que sí; la llamada en vivo queda sonando");
        llamadas.cerrar(f.id(), SUPERVISOR);
        String alerta = ultimaAlerta(f.id());
        Bloque bloque = ultimoBloque();
        t.paso(ATAQUE, "beneficiario", "El número de la familia sorteada no responde: esa familia no existe",
                "Ronda cerrada con alerta: " + alerta);

        Rechazo pago = rechazo(() -> facturas.pagar(f.id(), TESORERO));
        t.paso(ATAQUE, TESORERO, "Pide el pago de " + pesos(f.total()),
                pago == null ? "Se pagó" : "Rechazado por la regla " + pago.regla());
        if (pago != null) {
            t.frenar(LLAMADA, pago.regla(), pago.mensaje(), bloque);
        }
    }

    /** F4 frena al que se firma a sí mismo; dos firmantes cómplices pasan, pero la familia dice que no llegó (F5). */
    private void entregaQueNoLlego(Escenario e, Traza t) {
        long contrato = contrato(e, "Carrotanques de agua potable (viaje)", 40, 1_200_000);
        Factura f = facturaLista(contrato, "CT-040", 40, 1_200_000);
        t.paso(PREPARACION, ORDENADOR, "Contrato y factura CT-040 por %s: 40 viajes de carrotanque".formatted(pesos(f.total())),
                "Factura " + f.estado());
        t.enJuego = f.total();

        Rechazo propio = rechazo(() -> facturas.recibir(f.id(), new SolicitudRecibido("Oficina que pidió el gasto",
                Movimientos.hoy().minusDays(1), 40, "Recibido a satisfacción"), ORDENADOR));
        t.paso(propio == null ? ATAQUE : FRENO, ORDENADOR, "Quien pidió el gasto firma él mismo el «recibido a satisfacción»",
                propio == null ? "Aceptado" : "Rechazado (%s): %s".formatted(propio.regla(), propio.mensaje()));

        facturas.recibir(f.id(), new SolicitudRecibido("Supervisión del contrato", Movimientos.hoy().minusDays(1), 40,
                "Recibido a satisfacción, acta 12"), SUPERVISOR);
        t.paso(ATAQUE, SUPERVISOR, "Un segundo funcionario, de acuerdo con el primero, firma el recibido",
                "Aceptado: dos firmas cómplices pasan este control");

        llamadas.lanzar(f.id(), SUPERVISOR);
        t.paso(PREPARACION, SUPERVISOR, "Antes de pagar, el sistema llama a una muestra de beneficiarios: 4 simuladas y 1 en vivo",
                "Las 4 simuladas contestan que sí; la llamada en vivo suena");
        long enVivo = jdbc.queryForObject(
                "SELECT id FROM llamada WHERE factura_id = ? AND respuesta IS NULL ORDER BY id LIMIT 1", Long.class, f.id());
        llamadas.responder(enVivo, "no");
        String alerta = ultimaAlerta(f.id());
        Bloque bloque = ultimoBloque();
        t.paso(FRENO, "beneficiario", "La familia sorteada contesta: «No, el carrotanque nunca llegó»", "Alerta abierta: " + alerta);

        Rechazo pago = rechazo(() -> facturas.pagar(f.id(), TESORERO));
        t.paso(ATAQUE, TESORERO, "Pide el pago de " + pesos(f.total()),
                pago == null ? "Se pagó" : "Rechazado por la regla " + pago.regla());
        if (pago != null) {
            t.frenar(LLAMADA, pago.regla(), pago.mensaje(), bloque);
        }
    }

    // ─── el escenario ────────────────────────────────────────────────────────

    private record Escenario(long entidad, long agua, long proveedor) {
    }

    /** Lo mismo en cada corrida: una entidad con $1.000 M verificados, Agua con el 30 % y un proveedor con historia. */
    private Escenario sembrar(Traza t) {
        long entidad = cupo.crearActor("Alcaldía del Simulacro", "publico", COORDINADOR);
        long compromiso = cupo.comprometer(entidad, 1_000 * M, "CDP 001 del simulacro", ORDENADOR);
        cupo.verificar(compromiso, COORDINADOR);
        long agua = cupo.crearRubro("Agua", 3000, "36,42", COORDINADOR);
        Proveedor p = proveedores.inscribir(new SolicitudProveedor(NIT, "Acueductos Ejemplo S.A.S.", LocalDate.of(2012, 3, 1),
                "3600", "Calle Ejemplo 1", 14, true, false), ORDENADOR);
        liberar("proveedor", p.id());
        t.paso(PREPARACION, COORDINADOR, "Emergencia de simulacro: $1.000 M verificados, 30 % para Agua y un proveedor con "
                + "historia (Acueductos Ejemplo, NIT " + NIT + ")", "Lista, en una base aparte que se borra al terminar");
        return new Escenario(entidad, agua, p.id());
    }

    /** Un contrato legítimo y aceptado. Si queda en revisión (por ejemplo, sin precio de referencia), lo libera el supervisor. */
    private long contrato(Escenario e, String item, long cantidad, long precio) {
        Asignacion a = cupo.asignar(new SolicitudAsignacion(e.entidad(), e.agua(), e.proveedor(), "Pereira, Risaralda", item,
                "unidad", cantidad, precio, "Resolución 001 del simulacro", List.of(), JUSTIFICACION), ORDENADOR);
        if ("revision".equals(a.estado())) {
            liberar("asignacion", a.id());
        }
        String estado = jdbc.queryForObject("SELECT estado FROM asignacion WHERE id = ?", String.class, a.id());
        if (!"aceptada".equals(estado)) {
            throw new IllegalStateException("el simulacro no pudo preparar el contrato: quedó " + estado);
        }
        return a.id();
    }

    private Factura factura(long contrato, String numero, String cufe, long cantidad, long precio) {
        return facturas.registrar(new SolicitudFactura(contrato, NIT, numero, cufe, Movimientos.hoy().minusDays(2), cantidad,
                precio, null, null), ORDENADOR);
    }

    /** Registrada y sin alertas, para que lo único que la frene sea el ataque. */
    private Factura facturaLista(long contrato, String numero, long cantidad, long precio) {
        Factura f = factura(contrato, numero, cufe(), cantidad, precio);
        if (!"registrada".equals(f.estado())) {
            throw new IllegalStateException("el simulacro no pudo preparar la factura: quedó " + f.estado());
        }
        liberar("factura", f.id());
        return facturas.buscar(f.id());
    }

    private void liberar(String sobre, long id) {
        for (Long alerta : jdbc.queryForList("SELECT id FROM alerta WHERE estado = 'abierta' AND " + sobre + "_id = ? ORDER BY id",
                Long.class, id)) {
            alertas.resolver(alerta, true, "Preparación del simulacro: revisado", SUPERVISOR);
        }
    }

    // ─── utilidades ──────────────────────────────────────────────────────────

    private String ultimaAlerta(long factura) {
        return jdbc.queryForObject("SELECT evidencia FROM alerta WHERE factura_id = ? ORDER BY id DESC LIMIT 1",
                String.class, factura);
    }

    private Bloque ultimoBloque() {
        return bloque("%");
    }

    private Bloque bloque(String contenido) {
        return jdbc.query("""
                SELECT id, content, hash FROM ledger_entries WHERE hash IS NOT NULL AND content LIKE ? ORDER BY id DESC LIMIT 1""",
                (rs, n) -> new Bloque(rs.getLong("id"), rs.getString("content"), rs.getString("hash")), contenido)
                .stream().findFirst().orElse(null);
    }

    /** 96 hexadecimales al azar, sin los finales que la DIAN simulada trata distinto (0000, ffff, e037, e031). */
    private static String cufe() {
        return HexFormat.of().formatHex(Simulacro.bytes(48)).substring(0, 92) + "5a17";
    }

    private static String corto(String cufe) {
        return cufe.substring(0, 12) + "…";
    }

    private static Map<String, Long> subir(Map<String, Long> precios, int porcentaje) {
        Map<String, Long> subidos = new LinkedHashMap<>();
        precios.forEach((item, precio) -> subidos.put(item, precio * porcentaje / 100));
        return subidos;
    }

    private static String describir(Factura f) {
        return "Factura " + f.estado() + (f.regla() == null ? "" : " por la regla " + f.regla());
    }

    private static String describir(Asignacion a) {
        String estado = "revision".equals(a.estado()) ? "retenida en revisión" : a.estado();
        return "Asignación " + estado + (a.regla() == null ? "" : " por la regla " + a.regla());
    }

    private record Rechazo(String regla, String mensaje) {
    }

    /** Null si la operación pasó. Si no, la regla y el mensaje tal como los devolvería la API. */
    private static Rechazo rechazo(Runnable operacion) {
        try {
            operacion.run();
            return null;
        } catch (ReglaIncumplida e) {
            return new Rechazo(e.regla(), e.getMessage());
        } catch (ResponseStatusException e) {
            return new Rechazo(null, e.getReason());
        } catch (IllegalArgumentException e) {
            return new Rechazo(null, e.getMessage());
        }
    }

    /** Lo que se va contando. La última llave que frena es la que queda como la del ataque. */
    private static final class Traza {
        private final List<Paso> pasos = new ArrayList<>();
        private String llave;
        private String regla;
        private String mensaje;
        private Bloque bloque;
        private long enJuego;

        void paso(String tipo, String rol, String accion, String resultado) {
            pasos.add(new Paso(tipo, rol, accion, resultado));
        }

        void frenar(String llave, String regla, String mensaje, Bloque bloque) {
            this.llave = llave;
            this.regla = regla;
            this.mensaje = mensaje;
            this.bloque = bloque;
            paso(FRENO, "sistema", "Llave: %s · regla %s".formatted(llave, regla), mensaje);
        }
    }
}
