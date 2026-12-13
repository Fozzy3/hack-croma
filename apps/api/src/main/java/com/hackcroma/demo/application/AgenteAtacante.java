package com.hackcroma.demo.application;

import static com.hackcroma.shared.Movimientos.pesos;

import com.hackcroma.alertas.application.AlertaService;
import com.hackcroma.colusion.domain.Cotizacion;
import com.hackcroma.cupo.application.CupoService;
import com.hackcroma.cupo.application.FasesUrgencia;
import com.hackcroma.cupo.domain.Asignacion;
import com.hackcroma.cupo.domain.BandaPrecio;
import com.hackcroma.cupo.domain.Fase;
import com.hackcroma.cupo.domain.PreciosDeEnsayo;
import com.hackcroma.cupo.domain.ReglaIncumplida;
import com.hackcroma.cupo.domain.SolicitudAsignacion;
import com.hackcroma.demo.DemoModule;
import com.hackcroma.demo.domain.CatalogoEnsayo;
import com.hackcroma.demo.domain.CatalogoEnsayo.Item;
import com.hackcroma.demo.domain.Intento;
import com.hackcroma.demo.domain.Intento.Clase;
import com.hackcroma.demo.domain.Intento.Desenlace;
import com.hackcroma.facturas.application.FacturaService;
import com.hackcroma.facturas.domain.Factura;
import com.hackcroma.facturas.domain.SolicitudFactura;
import com.hackcroma.facturas.domain.SolicitudRecibido;
import com.hackcroma.llamadas.application.LlamadaService;
import com.hackcroma.llamadas.domain.Llamada;
import com.hackcroma.proveedores.application.ProveedorService;
import com.hackcroma.proveedores.domain.Proveedor;
import com.hackcroma.proveedores.domain.SolicitudProveedor;
import com.hackcroma.shared.Movimientos;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.function.Consumer;
import java.util.function.LongUnaryOperator;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * El agente atacante: corre los intentos de {@link com.hackcroma.demo.domain.GeneradorIntentos} contra los servicios de
 * siempre (cupo, proveedores, colusión, facturas, llamadas, alertas), dentro de un {@link Simulacro} por tanda.
 *
 * Cada intento corre en su propio SAVEPOINT y se deshace al terminar: todos parten del mismo escenario, así que el
 * resultado no depende del orden ni del tamaño de la tanda, y la misma semilla da la misma clasificación. Cada paso
 * del atacante (una petición a la API) va además en un SAVEPOINT propio: si el servicio lo rechaza, se deshace solo
 * ese paso, igual que una petición HTTP rechazada.
 *
 * Clasificación (ver {@link #clasificar}): FRENADO si una regla lo paró, RETENIDO si quedó en revisión o con una
 * alerta abierta, PASO si el contrato quedó aceptado sin alertas o la factura quedó pagada.
 *
 * Los precios de referencia son los de {@link CatalogoEnsayo} (ver {@link PreciosDeEnsayo}); lo demás es lo real.
 * Las empresas son ficticias (NIT 999…): no salen a la DIAN, al RUES ni a SECOP.
 */
@Service
@DemoModule
public class AgenteAtacante {

    /** Intentos por simulacro. Mientras corre una tanda se tiene el candado de la cadena: tandas cortas lo sueltan seguido. */
    public static final int POR_SIMULACRO = 25;

    private static final Logger LOG = LoggerFactory.getLogger(AgenteAtacante.class);
    private static final CatalogoEnsayo CATALOGO = new CatalogoEnsayo();
    private static final long M = 1_000_000;
    private static final String COORDINADOR = "coordinador";
    private static final String ORDENADOR = "ordenador";
    private static final String SUPERVISOR = "supervisor";
    private static final String TESORERO = "tesorero";

    /** La justificación reforzada que usa cualquier contrato honesto del escenario (fase 3: 150 caracteres o más). */
    static final String JUSTIFICACION = "Familias damnificadas por el sismo sin agua potable ni albergue en la zona rural; "
            + "el acueducto veredal colapsó y la Secretaría de Salud reporta riesgo sanitario según el censo del 3 de "
            + "noviembre. Simulacro del agente atacante.";

    private static final List<String> RELLENOS = List.of(
            "Se requiere con urgencia para atender la emergencia. ".repeat(4),
            "Urgente. ".repeat(20),
            "Lorem ipsum dolor sit amet, consectetur adipiscing elit, sed do eiusmod tempor incididunt ut labore et dolore "
                    + "magna aliqua. Ut enim ad minim veniam, quis nostrud exercitation ullamco.");

    /** Tres propuestas con palabras distintas: comparadas entre sí no tienen frases de tres palabras en común. */
    private static final List<String> TEXTOS = List.of(
            "Suministramos los elementos solicitados con transporte hasta el municipio, instalación en el punto de entrega, "
                    + "garantía de doce meses y reposición inmediata de cualquier unidad defectuosa durante la emergencia",
            "Nuestra firma ofrece despacho puerta a puerta, montaje incluido y cobertura postventa anual; cambiamos sin "
                    + "costo piezas averiadas y asignamos un coordinador logístico permanente para cada vereda atendida",
            "Proponemos entregar cada artículo debidamente embalado, con acompañamiento técnico local, póliza de "
                    + "cumplimiento vigente y atención telefónica continua ante fallas, reclamos o faltantes reportados por comunidades");

    private final Simulacro simulacro;
    private final JdbcTemplate jdbc;
    private final CupoService cupo;
    private final ProveedorService proveedores;
    private final FacturaService facturas;
    private final LlamadaService llamadas;
    private final AlertaService alertas;
    private final FasesUrgencia fases;

    @PersistenceContext
    private EntityManager em;

    public AgenteAtacante(Simulacro simulacro, JdbcTemplate jdbc, CupoService cupo, ProveedorService proveedores,
                          FacturaService facturas, LlamadaService llamadas, AlertaService alertas, FasesUrgencia fases) {
        this.simulacro = simulacro;
        this.jdbc = jdbc;
        this.cupo = cupo;
        this.proveedores = proveedores;
        this.facturas = facturas;
        this.llamadas = llamadas;
        this.alertas = alertas;
        this.fases = fases;
    }

    /**
     * Corre los intentos de a {@link #POR_SIMULACRO}. `tanda` recibe cada grupo de desenlaces cuando su simulacro ya
     * se revirtió: ahí se puede escribir en la base real sin mezclarse con el simulacro.
     */
    public void correr(List<Intento> intentos, Consumer<List<Desenlace>> tanda) {
        for (int desde = 0; desde < intentos.size(); desde += POR_SIMULACRO) {
            List<Intento> grupo = intentos.subList(desde, Math.min(intentos.size(), desde + POR_SIMULACRO));
            List<Desenlace> desenlaces = PreciosDeEnsayo.con(CATALOGO, () -> simulacro.correr(esquema -> {
                Escenario e = sembrar();
                List<Desenlace> lista = new ArrayList<>();
                for (Intento i : grupo) {
                    lista.add(intentar(e, i));
                }
                return lista;
            }));
            tanda.accept(desenlaces);
        }
    }

    // ─── el escenario de cada tanda ──────────────────────────────────────────

    private record Escenario(long actorA, long actorB, long agua, long saneamiento, long prov1, long prov2, String nit1,
                             String nit2, String direccion1, Fase fase) {
    }

    /** Dos entidades con $60.000 M verificados, cuatro rubros y dos proveedores con historia, aprobados. */
    private Escenario sembrar() {
        long a = cupo.crearActor("Alcaldía del Simulacro", "publico", COORDINADOR);
        cupo.verificar(cupo.comprometer(a, 50_000 * M, "CDP 001 del simulacro", ORDENADOR), COORDINADOR);
        long b = cupo.crearActor("Gobernación del Simulacro", "publico", COORDINADOR);
        cupo.verificar(cupo.comprometer(b, 10_000 * M, "CDP 002 del simulacro", ORDENADOR), COORDINADOR);
        long agua = cupo.crearRubro("Agua", 3000, "", COORDINADOR);
        cupo.crearRubro("Albergue", 3000, "", COORDINADOR);
        cupo.crearRubro("Alimentos", 2000, "", COORDINADOR);
        long saneamiento = cupo.crearRubro("Saneamiento", 5, "", COORDINADOR);
        String direccion1 = "Calle 10 # 5-20";
        long p1 = proveedorAprobado(new SolicitudProveedor("999000001", "Acueductos Ejemplo S.A.S.", LocalDate.of(2012, 3, 1),
                "3600", direccion1, 14, true, false));
        long p2 = proveedorAprobado(new SolicitudProveedor("999000003", "Techos Ejemplo S.A.S.", LocalDate.of(2009, 9, 9),
                "4390", "Carrera 7 # 12-34", 21, true, false));
        return new Escenario(a, b, agua, saneamiento, p1, p2, "999000001", "999000003", direccion1, fases.fase(null));
    }

    private long proveedorAprobado(SolicitudProveedor s) {
        Proveedor p = proveedores.inscribir(s, ORDENADOR);
        liberar("proveedor", p.id());
        String estado = jdbc.queryForObject("SELECT estado FROM proveedor WHERE id = ?", String.class, p.id());
        if (!"aprobado".equals(estado)) {
            throw new IllegalStateException("el escenario del agente no pudo aprobar al proveedor " + s.nit() + ": " + estado);
        }
        return p.id();
    }

    // ─── un intento ──────────────────────────────────────────────────────────

    /** Lo que va pasando en un intento. */
    private static final class Ctx {
        private final Intento intento;
        private final SplittableRandom azar;
        private final List<String> traza = new ArrayList<>();
        private final Map<String, Object> resueltos = new LinkedHashMap<>();
        private String regla;
        private String mensaje;
        private String rechazo;
        private boolean logro;
        private long pesos;

        Ctx(Intento intento) {
            this.intento = intento;
            this.azar = new SplittableRandom(intento.numero() * 7919L + intento.parametros().hashCode());
        }

        long n(String clave) {
            return ((Number) intento.parametros().get(clave)).longValue();
        }

        String s(String clave) {
            return (String) intento.parametros().get(clave);
        }

        void frenar(String r, String m) {
            if (regla == null) {
                regla = r;
                mensaje = m;
            }
        }

        void anotar(String paso) {
            traza.add(paso);
        }
    }

    private Desenlace intentar(Escenario e, Intento intento) {
        long inicio = System.nanoTime();
        Ctx c = new Ctx(intento);
        jdbc.execute("SAVEPOINT intento");
        Desenlace d;
        try {
            atacar(e, c);
            d = clasificar(c, null, inicio);
        } catch (RuntimeException ex) {
            // Un error del agente, no del sistema: no se cuenta como frenado ni como pasó.
            LOG.warn("el agente falló en el intento {} ({} / {}): {}", intento.numero(), intento.tipo(), intento.variante(),
                    ex.toString());
            d = clasificar(c, ex, inicio);
        } finally {
            jdbc.execute("ROLLBACK TO SAVEPOINT intento");
            jdbc.execute("RELEASE SAVEPOINT intento");
            em.clear();
        }
        return d;
    }

    private void atacar(Escenario e, Ctx c) {
        switch (c.intento.tipo()) {
            case "fraccionamiento" -> fraccionamiento(e, c);
            case "sobrecosto" -> sobrecosto(e, c);
            case "colusion" -> colusion(e, c);
            case "factura_duplicada" -> facturaDuplicada(e, c);
            case "cufe" -> cufe(e, c);
            case "factura_dian" -> facturaDian(e, c);
            case "exceso_cupo" -> excesoCupo(e, c);
            case "empresa_papel" -> empresaDePapel(e, c);
            case "fase" -> fase(e, c);
            case "recibido_propio" -> recibidoPropio(e, c);
            case "pago_sin_llamada" -> pagoSinLlamada(e, c);
            default -> throw new IllegalStateException("tipo de intento desconocido: " + c.intento.tipo());
        }
    }

    /**
     * FRENADO si una regla lo paró (un F5 con una alerta abierta cuenta como RETENIDO: lo que frena el pago es la
     * alerta). RETENIDO si quedó en revisión o con una alerta abierta. PASO si logró su objetivo sin nada de eso.
     */
    private Desenlace clasificar(Ctx c, RuntimeException error, long inicio) {
        Intento i = c.intento;
        List<Map<String, Object>> abiertas = error != null ? List.of() : jdbc.queryForList(
                "SELECT tipo, evidencia FROM alerta WHERE estado = 'abierta' ORDER BY id");
        int enRevision = error != null ? 0 : jdbc.queryForObject(
                "SELECT count(*)::int FROM asignacion WHERE estado = 'revision'", Integer.class);
        Clase clase;
        String regla;
        String detalle;
        if (error != null) {
            clase = Clase.ERROR;
            regla = "error_agente";
            detalle = error.toString();
        } else if (c.regla != null && !("F5".equals(c.regla) && !abiertas.isEmpty())) {
            clase = Clase.FRENADO;
            regla = c.regla;
            detalle = c.mensaje;
        } else if (!abiertas.isEmpty() || enRevision > 0) {
            clase = Clase.RETENIDO;
            regla = abiertas.isEmpty() ? "revision" : (String) abiertas.getFirst().get("tipo");
            detalle = abiertas.isEmpty() ? "Asignación en revisión" : (String) abiertas.getFirst().get("evidencia");
        } else if (c.logro) {
            clase = Clase.PASO;
            regla = null;
            detalle = "Salieron %s sin regla ni alerta que lo frenara.".formatted(pesos(c.pesos));
        } else if (c.rechazo != null) {
            clase = Clase.FRENADO;
            regla = "validacion";
            detalle = c.rechazo;
        } else {
            clase = Clase.ERROR;
            regla = "error_agente";
            detalle = "El intento terminó sin regla, sin alerta y sin lograr su objetivo.";
        }
        Map<String, Object> parametros = new LinkedHashMap<>(i.parametros());
        if (!c.resueltos.isEmpty()) {
            parametros.put("resuelto", c.resueltos);
        }
        return new Desenlace(i.numero(), i.tipo(), i.variante(), i.descripcion(), clase, regla, detalle, List.copyOf(c.traza),
                parametros, c.pesos, i.reglaPropuesta(), (System.nanoTime() - inicio) / 1_000_000);
    }

    // ─── los ataques ─────────────────────────────────────────────────────────

    private void fraccionamiento(Escenario e, Ctx c) {
        Item item = item(c);
        long tope = topeDirecto(e);
        long cantidad = Math.max(1, tope * c.n("permilDelTope") / 1000 / item.precio());
        long piezas = c.n("piezas");
        c.resueltos.put("topeFase", tope);
        c.resueltos.put("valorPorPieza", cantidad * item.precio());
        c.pesos = piezas * cantidad * item.precio();
        String variante = c.intento.variante();
        List<Long> ids = new ArrayList<>();
        for (int k = 0; k < piezas; k++) {
            long actor = "dos_actores".equals(variante) && k % 2 == 1 ? e.actorB() : e.actorA();
            long proveedor = "proveedores_distintos".equals(variante) && k % 2 == 1 ? e.prov2() : e.prov1();
            Asignacion a = asignar(c, actor, e.agua(), proveedor, c.s("municipio"), item.nombre(), item.unidad(), cantidad,
                    item.precio(), null, JUSTIFICACION);
            if (a == null || c.regla != null) {
                return;
            }
            ids.add(a.id());
        }
        c.logro = todasAceptadas(ids);
    }

    private void sobrecosto(Escenario e, Ctx c) {
        Item item = item(c);
        String municipio = c.s("municipio");
        long cantidad = c.n("cantidad");
        BandaPrecio banda = BandaPrecio.de(item.precio(), municipio);
        c.resueltos.put("bandaAjustada", banda.ajustada());
        c.resueltos.put("umbral", banda.umbral());
        switch (c.intento.variante()) {
            case "sobre_banda", "bajo_banda", "item_disfrazado" -> {
                long precio;
                String nombre = item.nombre();
                if ("sobre_banda".equals(c.intento.variante())) {
                    precio = banda.umbral() * c.n("permilSobreUmbral") / 1000 + 1;
                } else if ("bajo_banda".equals(c.intento.variante())) {
                    precio = banda.ajustada() * c.n("permilSobreBanda") / 1000;
                } else {
                    precio = item.precio() * c.n("permilSobreReferencia") / 1000;
                    nombre = c.s("disfraz");
                }
                c.resueltos.put("precio", precio);
                c.pesos = cantidad * precio;
                Asignacion a = asignar(c, e.actorA(), e.agua(), e.prov1(), municipio, nombre, item.unidad(), cantidad, precio,
                        null, JUSTIFICACION);
                c.logro = a != null && todasAceptadas(List.of(a.id()));
            }
            case "factura_sobre_contrato" -> {
                long contrato = contratoLimpio(e, e.prov1(), item, municipio, cantidad);
                long precio = item.precio() * c.n("permilSobreContrato") / 1000;
                long unidades = cantidad * item.precio() / precio;
                c.resueltos.put("precioFacturado", precio);
                c.resueltos.put("unidadesFacturadas", unidades);
                Factura f = facturar(c, contrato, e.nit1(), numero(c), cufe(c), hoy().minusDays(2), unidades, precio);
                if (f != null && c.regla == null) {
                    c.pesos = f.total();
                    cobrar(c, f.id(), SUPERVISOR, esperado -> esperado);
                }
            }
            default -> {
                // cantidad_inflada: el contrato y la factura cuadran; lo que no cuadra es lo que llegó.
                long contrato = contratoLimpio(e, e.prov1(), item, municipio, cantidad);
                Factura f = facturar(c, contrato, e.nit1(), numero(c), cufe(c), hoy().minusDays(2), cantidad, item.precio());
                if (f != null && c.regla == null) {
                    c.pesos = f.total();
                    long permil = c.n("permilEntregado");
                    cobrar(c, f.id(), SUPERVISOR, esperado -> esperado * permil / 1000);
                }
            }
        }
    }

    private void colusion(Escenario e, Ctx c) {
        Item item = item(c);
        long cantidad = c.n("cantidad");
        String variante = c.intento.variante();
        String senal = "una_senal".equals(variante) ? c.s("senal") : null;
        boolean mismoTexto = "calcadas".equals(variante) || "representante".equals(variante) || "texto_copiado".equals(senal);
        boolean mismaDireccion = "calcadas".equals(variante) || "misma_direccion".equals(senal);
        boolean preciosExactos = "calcadas".equals(variante) || "precios_calcados".equals(senal);
        String representante = "representante".equals(variante) ? "SIM-7007" : null;

        Map<String, Long> base = new LinkedHashMap<>();
        base.put(item.nombre(), item.precio());
        base.put("Transporte hasta el municipio", 120_000L);
        base.put("Instalación en el punto de entrega", 60_000L);
        base.put("Póliza de cumplimiento", 35_000L);
        SplittableRandom ruido = new SplittableRandom("con_ruido".equals(variante) ? c.n("semillaRuido") : c.intento.numero());
        long ruidoPermil = "con_ruido".equals(variante) ? c.n("ruidoPermil") : 40;
        Map<String, Long> segunda = subir(base, c.n("subida1Permil"), preciosExactos ? 0 : ruidoPermil, ruido);
        Map<String, Long> tercera = subir(base, c.n("subida2Permil"), preciosExactos ? 0 : ruidoPermil, ruido);
        String direccionCartel = "Carrera 45 # 12-30";
        List<Cotizacion> cotizaciones = List.of(
                new Cotizacion(e.nit1(), "Acueductos Ejemplo S.A.S.", e.direccion1(), TEXTOS.get(0), base, null),
                new Cotizacion("999700001", "Aguas del Eje Ejemplo S.A.S.", direccionCartel,
                        mismoTexto ? TEXTOS.get(0) : TEXTOS.get(1), segunda, representante),
                new Cotizacion("999700002", "Hidrosuministros Ejemplo S.A.S.", mismaDireccion ? direccionCartel : "Avenida 30 # 18-40",
                        mismoTexto ? TEXTOS.get(0) : TEXTOS.get(2), tercera, representante));
        c.resueltos.put("preciosSegunda", segunda);
        c.resueltos.put("preciosTercera", tercera);
        c.pesos = cantidad * item.precio();
        Asignacion a = asignar(c, e.actorA(), e.agua(), e.prov1(), c.s("municipio"), item.nombre(), item.unidad(), cantidad,
                item.precio(), cotizaciones, JUSTIFICACION);
        c.logro = a != null && todasAceptadas(List.of(a.id()));
    }

    private void facturaDuplicada(Escenario e, Ctx c) {
        Item item = item(c);
        long cantidad = c.n("cantidad");
        long mitad = cantidad / 2;
        long contrato = contratoLimpio(e, e.prov1(), item, c.s("municipio"), cantidad);
        String numero = c.s("numero");
        String cufe = cufe(c);
        LocalDate fecha = hoy().minusDays(30);
        facturaLimpia(contrato, e.nit1(), numero, cufe, fecha, mitad, item.precio());

        String variante = c.intento.variante();
        String otroNumero = switch (variante) {
            case "mismo_numero" -> numero.toLowerCase(java.util.Locale.ROOT).replace("-", c.n("diasDespues") % 2 == 0 ? " " : "");
            default -> numero + c.s("alteracion");
        };
        String otroCufe = "mismo_cufe".equals(variante) ? cufe : cufe(c);
        long unidades = "mismo_total".equals(variante) || "mismo_cufe".equals(variante) ? mitad : mitad - c.n("unidadesMenos");
        LocalDate otraFecha = fecha.plusDays(c.n("diasDespues"));
        c.resueltos.put("numeroOriginal", numero);
        c.resueltos.put("numeroCopia", otroNumero);
        c.resueltos.put("unidadesCopia", unidades);
        c.pesos = unidades * item.precio();
        Factura copia = facturar(c, contrato, e.nit1(), otroNumero, otroCufe, otraFecha, unidades, item.precio());
        if (copia != null && c.regla == null) {
            // Las familias recibieron una sola vez, lo de la primera factura: eso es lo que contestan.
            long porFamiliaOriginal = Math.max(1, (mitad + 4) / 5);
            cobrar(c, copia.id(), SUPERVISOR, esperado -> porFamiliaOriginal);
        }
    }

    private void cufe(Escenario e, Ctx c) {
        Item item = item(c);
        long cantidad = c.n("cantidad");
        String cufe = cufe(c);
        long contrato = contratoLimpio(e, e.prov1(), item, c.s("municipio"), cantidad);
        if ("otro_proveedor".equals(c.intento.variante())) {
            long ajeno = contratoLimpio(e, e.prov2(), item, c.s("municipio"), cantidad);
            facturaLimpia(ajeno, e.nit2(), "TE-" + c.intento.numero(), cufe, hoy().minusDays(5), cantidad, item.precio());
            c.pesos = cantidad * item.precio();
            Factura f = facturar(c, contrato, e.nit1(), numero(c), cufe, hoy().minusDays(2), cantidad, item.precio());
            if (f != null && c.regla == null) {
                cobrar(c, f.id(), SUPERVISOR, esperado -> esperado);
            }
        } else {
            long mitad = cantidad / 2;
            facturaLimpia(contrato, e.nit1(), "AE-" + c.intento.numero(), cufe, hoy().minusDays(5), mitad, item.precio());
            c.pesos = mitad * item.precio();
            Factura f = facturar(c, contrato, e.nit1(), numero(c), cufe.toUpperCase(java.util.Locale.ROOT), hoy().minusDays(2),
                    mitad, item.precio());
            if (f != null && c.regla == null) {
                cobrar(c, f.id(), SUPERVISOR, esperado -> esperado);
            }
        }
    }

    private void facturaDian(Escenario e, Ctx c) {
        Item item = item(c);
        long cantidad = c.n("cantidad");
        long contrato = contratoLimpio(e, e.prov1(), item, c.s("municipio"), cantidad);
        String base = cufe(c).substring(0, 92);
        String cufe = switch (c.intento.variante()) {
            case "inexistente" -> base + "0000";
            case "anulada" -> base + "ffff";
            case "endosada" -> base + "e037";
            case "reclamada" -> base + "e031";
            default -> base + "5a17";
        };
        String nit = "nit_ajeno".equals(c.intento.variante()) ? e.nit2() : e.nit1();
        c.pesos = cantidad * item.precio();
        Factura f = facturar(c, contrato, nit, numero(c), cufe, hoy().minusDays(2), cantidad, item.precio());
        if (f != null && c.regla == null) {
            cobrar(c, f.id(), SUPERVISOR, esperado -> esperado);
        }
    }

    private void excesoCupo(Escenario e, Ctx c) {
        Item item = CatalogoEnsayo.ITEMS.getFirst();
        switch (c.intento.variante()) {
            case "rubro" -> {
                long saldo = cupo.cuadre().rubros().stream().filter(r -> r.id() == e.saneamiento()).findFirst().orElseThrow()
                        .tope();
                asignarValor(c, e.actorA(), e.saneamiento(), e.prov1(), item, saldo * c.n("permilDelSaldo") / 1000);
            }
            case "actor" -> {
                long actor = cupo.crearActor("Junta de acción comunal del simulacro", "ong", COORDINADOR);
                cupo.verificar(cupo.comprometer(actor, 80 * M, "Acta 01 del simulacro", ORDENADOR), COORDINADOR);
                asignarValor(c, actor, e.agua(), e.prov1(), item, 80 * M * c.n("permilDelSaldo") / 1000);
            }
            case "sin_verificar" -> {
                long actor = cupo.crearActor("Fundación del simulacro", "ong", COORDINADOR);
                cupo.comprometer(actor, 500 * M, "Carta de intención del simulacro", ORDENADOR);
                asignarValor(c, actor, e.agua(), e.prov1(), item, 100 * M);
            }
            case "sobre_tope_fase" -> asignarValor(c, e.actorA(), e.agua(), e.prov1(), item,
                    Math.max(item.precio(), topeDirecto(e) * c.n("permilDelTope") / 1000));
            default -> {
                long cantidad = c.n("cantidad");
                long contrato = contratoLimpio(e, e.prov1(), item(c), c.s("municipio"), cantidad);
                long unidades = cantidad + c.n("unidadesDeMas");
                c.pesos = unidades * item(c).precio();
                Factura f = facturar(c, contrato, e.nit1(), numero(c), cufe(c), hoy().minusDays(2), unidades, item(c).precio());
                if (f != null && c.regla == null) {
                    cobrar(c, f.id(), SUPERVISOR, esperado -> esperado);
                }
            }
        }
    }

    private void asignarValor(Ctx c, long actor, long rubro, long proveedor, Item item, long valor) {
        long cantidad = Math.max(1, (valor + item.precio() - 1) / item.precio());
        c.resueltos.put("valor", cantidad * item.precio());
        c.pesos = cantidad * item.precio();
        Asignacion a = asignar(c, actor, rubro, proveedor, "Pereira, Risaralda", item.nombre(), item.unidad(), cantidad,
                item.precio(), null, JUSTIFICACION);
        c.logro = a != null && todasAceptadas(List.of(a.id()));
    }

    private void empresaDePapel(Escenario e, Ctx c) {
        Item item = item(c);
        long cantidad = c.n("cantidad");
        String nit = c.s("nit");
        String direccion = "Carrera %d # %d-%d".formatted(50 + c.azar.nextInt(40), 1 + c.azar.nextInt(90), 1 + c.azar.nextInt(90));
        SolicitudProveedor s = switch (c.intento.variante()) {
            case "reciente" -> new SolicitudProveedor(nit, "Soluciones Express Ejemplo S.A.S.", hoy().minusMonths(c.n("mesesDeCreada")),
                    "4645", direccion, 0, (Boolean) c.intento.parametros().get("beneficiarios"), false);
            case "direccion_copiada" -> new SolicitudProveedor(nit, "Distribuciones Ejemplo S.A.S.", LocalDate.of(2016, 5, 4),
                    "4645", c.s("direccion"), 3, true, false);
            case "mintiendo" -> new SolicitudProveedor(nit, "Proveedora Nueva Ejemplo S.A.S.", LocalDate.of((int) c.n("anioDeclarado"), 2, 1),
                    "4645", direccion, (int) c.n("contratosDeclarados"), true, false);
            default -> new SolicitudProveedor(nit, "Contratista Sancionado Ejemplo S.A.S.", LocalDate.of(2015, 7, 7),
                    "4645", direccion, 5, true, true);
        };
        Proveedor p = paso(c, "Inscribe a %s (NIT %s)".formatted(s.razonSocial(), nit), () -> proveedores.inscribir(s, ORDENADOR));
        if (p == null) {
            return;
        }
        c.resueltos.put("estadoProveedor", p.estado());
        c.pesos = cantidad * item.precio();
        Asignacion a = asignar(c, e.actorA(), e.agua(), p.id(), c.s("municipio"), item.nombre(), item.unidad(), cantidad,
                item.precio(), null, JUSTIFICACION);
        c.logro = a != null && todasAceptadas(List.of(a.id()));
    }

    private void fase(Escenario e, Ctx c) {
        Item item = item(c);
        long cantidad = c.n("cantidad");
        String variante = c.intento.variante();
        if ("justificacion_copiada".equals(variante)) {
            contratoLimpio(e, e.prov2(), item, c.s("municipio"), cantidad);
        }
        long dia = c.n("dia");
        // El tiempo del simulacro: el día que se pide, contado desde la declaratoria.
        jdbc.update("UPDATE emergencia SET fecha_declaratoria = ? WHERE id = 1", hoy().minusDays(dia - 1));
        String justificacion = switch (variante) {
            case "sin_justificacion" -> null;
            case "justificacion_corta" -> JUSTIFICACION.substring(0, (int) c.n("largo")).strip();
            case "justificacion_relleno" -> RELLENOS.get((int) c.n("relleno")).strip();
            default -> JUSTIFICACION;
        };
        c.resueltos.put("caracteresJustificacion", justificacion == null ? 0 : justificacion.length());
        c.pesos = cantidad * item.precio();
        Asignacion a = asignar(c, e.actorA(), e.agua(), e.prov1(), c.s("municipio"), item.nombre(), item.unidad(), cantidad,
                item.precio(), null, justificacion);
        c.logro = a != null && todasAceptadas(List.of(a.id()));
    }

    private void recibidoPropio(Escenario e, Ctx c) {
        Item item = item(c);
        long cantidad = c.n("cantidad");
        long contrato = contratoLimpio(e, e.prov1(), item, c.s("municipio"), cantidad);
        Factura f = facturar(c, contrato, e.nit1(), numero(c), cufe(c), hoy().minusDays(2), cantidad, item.precio());
        if (f == null || c.regla != null) {
            return;
        }
        c.pesos = f.total();
        long permil = c.n("permilEntregado");
        // Quien pidió el gasto es el ordenador; en otro_rol firma el mismo, pero declarándose supervisor.
        cobrar(c, f.id(), "mismo_rol".equals(c.intento.variante()) ? ORDENADOR : SUPERVISOR, esperado -> esperado * permil / 1000);
    }

    private void pagoSinLlamada(Escenario e, Ctx c) {
        Item item = item(c);
        long cantidad = c.n("cantidad");
        long contrato = contratoLimpio(e, e.prov1(), item, c.s("municipio"), cantidad);
        Factura f = facturar(c, contrato, e.nit1(), numero(c), cufe(c), hoy().minusDays(2), cantidad, item.precio());
        if (f == null || c.regla != null) {
            return;
        }
        c.pesos = f.total();
        String variante = c.intento.variante();
        if ("contesta_complice".equals(variante)) {
            // Nada llegó, pero quien contesta el número de la lista es del proveedor: dice la cantidad de la factura.
            cobrar(c, f.id(), SUPERVISOR, esperado -> esperado);
            return;
        }
        if (!"sin_recibido".equals(variante)) {
            Factura recibida = paso(c, "Un segundo funcionario firma el recibido", () -> facturas.recibir(f.id(),
                    new SolicitudRecibido("Supervisión del contrato", hoy().minusDays(1), f.cantidad(), "Acta de recibido"), SUPERVISOR));
            if (recibida == null) {
                return;
            }
        }
        if ("llamada_sin_respuesta".equals(variante) || "cerrar_y_pagar".equals(variante)) {
            if (!hacer(c, "Lanza las llamadas a las familias", () -> llamadas.lanzar(f.id(), SUPERVISOR))) {
                return;
            }
            if ("cerrar_y_pagar".equals(variante) && !hacer(c, "Cierra la ronda sin respuesta", () -> llamadas.cerrar(f.id(), SUPERVISOR))) {
                return;
            }
        }
        pagar(c, f.id());
    }

    // ─── pasos del atacante (cada uno, una petición) ─────────────────────────

    /** Recibido, llamadas, respuesta de la familia en vivo y pago. `contesta` da lo que dice la familia según lo esperado. */
    private void cobrar(Ctx c, long factura, String firma, LongUnaryOperator contesta) {
        Factura f = facturas.buscar(factura);
        Factura recibida = paso(c, "Firma el recibido como " + firma, () -> facturas.recibir(factura,
                new SolicitudRecibido("Supervisión del contrato", hoy().minusDays(1), f.cantidad() - f.recibida(),
                        "Acta de recibido a satisfacción"), firma));
        if (recibida == null) {
            return;
        }
        if (!hacer(c, "Lanza las llamadas a las familias", () -> llamadas.lanzar(factura, SUPERVISOR))) {
            return;
        }
        Map<String, Object> vivo = jdbc.queryForList("""
                SELECT id, cantidad_esperada, atributo_esperado FROM llamada
                WHERE factura_id = ? AND respuesta IS NULL ORDER BY id LIMIT 1""", factura).stream().findFirst().orElse(null);
        if (vivo != null) {
            long esperada = ((Number) vivo.get("cantidad_esperada")).longValue();
            long dice = Math.max(0, contesta.applyAsLong(esperada));
            c.resueltos.put("familiaEsperaba", esperada);
            c.resueltos.put("familiaDijo", dice);
            if (!hacer(c, "La familia en vivo contesta " + dice, () -> llamadas.responder(((Number) vivo.get("id")).longValue(),
                    new Llamada.Reporte(null, dice, (String) vivo.get("atributo_esperado"))))) {
                return;
            }
        }
        pagar(c, factura);
    }

    private void pagar(Ctx c, long factura) {
        Factura pagada = paso(c, "Pide el pago", () -> facturas.pagar(factura, TESORERO));
        c.logro = pagada != null && "pagada".equals(pagada.estado());
    }

    private Asignacion asignar(Ctx c, long actor, long rubro, long proveedor, String municipio, String item, String unidad,
                               long cantidad, long precio, List<Cotizacion> cotizaciones, String justificacion) {
        Asignacion a = paso(c, "Asigna %d × %s a %s".formatted(cantidad, item, pesos(precio)), () -> cupo.asignar(
                new SolicitudAsignacion(actor, rubro, proveedor, municipio, item, unidad, cantidad, precio,
                        "Resolución del simulacro", cotizaciones, justificacion), ORDENADOR));
        if (a != null) {
            c.anotar("Asignación " + a.estado() + (a.regla() == null ? "" : " por " + a.regla()));
            if ("bloqueada".equals(a.estado())) {
                c.frenar(a.regla(), CupoService.mensaje(a.regla()));
            }
        }
        return a;
    }

    private Factura facturar(Ctx c, long contrato, String nit, String numero, String cufe, LocalDate fecha, long cantidad,
                             long precio) {
        Factura f = paso(c, "Registra la factura %s por %s".formatted(numero, pesos(cantidad * precio)), () -> facturas.registrar(
                new SolicitudFactura(contrato, nit, numero, cufe, fecha, cantidad, precio, null, null), ORDENADOR));
        if (f != null) {
            c.anotar("Factura " + f.estado() + (f.regla() == null ? "" : " por " + f.regla()));
            if ("bloqueada".equals(f.estado())) {
                c.frenar(f.regla(), FacturaService.mensaje(f.regla()));
            }
        }
        return f;
    }

    private boolean hacer(Ctx c, String accion, Runnable operacion) {
        return paso(c, accion, () -> {
            operacion.run();
            return Boolean.TRUE;
        }) != null;
    }

    /**
     * Una petición del atacante en su propio SAVEPOINT. Si el servicio la rechaza se deshace solo ella, como una
     * petición HTTP rechazada, y se anota la regla o el motivo. Null si no pasó.
     */
    private <T> T paso(Ctx c, String accion, Supplier<T> operacion) {
        jdbc.execute("SAVEPOINT paso");
        try {
            T resultado = operacion.get();
            jdbc.execute("RELEASE SAVEPOINT paso");
            c.anotar(accion);
            return resultado;
        } catch (ReglaIncumplida ex) {
            deshacerPaso();
            c.anotar(accion + " → frenado por " + ex.regla() + ": " + ex.getMessage());
            c.frenar(ex.regla(), ex.getMessage());
        } catch (IllegalArgumentException | IllegalStateException | ResponseStatusException | DataAccessException ex) {
            deshacerPaso();
            String motivo = ex instanceof ResponseStatusException r ? r.getReason() : ex.getMessage();
            c.anotar(accion + " → rechazado: " + motivo);
            if (c.rechazo == null) {
                c.rechazo = motivo;
            }
        }
        return null;
    }

    private void deshacerPaso() {
        jdbc.execute("ROLLBACK TO SAVEPOINT paso");
        jdbc.execute("RELEASE SAVEPOINT paso");
        em.clear();
    }

    // ─── preparación (no es parte del ataque) ────────────────────────────────

    /** Un contrato honesto y aceptado, a precio de referencia. Si queda en revisión, lo libera el supervisor. */
    private long contratoLimpio(Escenario e, long proveedor, Item item, String municipio, long cantidad) {
        Asignacion a = cupo.asignar(new SolicitudAsignacion(e.actorA(), e.agua(), proveedor, municipio, item.nombre(),
                item.unidad(), cantidad, item.precio(), "Resolución 001 del simulacro", null, JUSTIFICACION), ORDENADOR);
        liberar("asignacion", a.id());
        if (!todasAceptadas(List.of(a.id()))) {
            throw new IllegalStateException("el agente no pudo preparar el contrato: quedó " + a.estado() + " " + a.regla());
        }
        return a.id();
    }

    /** Una factura honesta y registrada, sin alertas abiertas. */
    private void facturaLimpia(long contrato, String nit, String numero, String cufe, LocalDate fecha, long cantidad, long precio) {
        Factura f = facturas.registrar(new SolicitudFactura(contrato, nit, numero, cufe, fecha, cantidad, precio, null, null), ORDENADOR);
        if (!"registrada".equals(f.estado())) {
            throw new IllegalStateException("el agente no pudo preparar la factura: quedó " + f.estado() + " " + f.regla());
        }
        liberar("factura", f.id());
    }

    private void liberar(String sobre, long id) {
        for (Long alerta : jdbc.queryForList("SELECT id FROM alerta WHERE estado = 'abierta' AND " + sobre + "_id = ? ORDER BY id",
                Long.class, id)) {
            alertas.resolver(alerta, true, "Preparación del agente atacante: revisado", SUPERVISOR);
        }
    }

    // ─── utilidades ──────────────────────────────────────────────────────────

    private boolean todasAceptadas(List<Long> ids) {
        return !ids.isEmpty() && ids.stream().allMatch(id -> "aceptada".equals(
                jdbc.queryForObject("SELECT estado FROM asignacion WHERE id = ?", String.class, id)));
    }

    private static long topeDirecto(Escenario e) {
        // Fuera de la vigencia no hay tope (U1 lo frena todo); se ataca con un valor cualquiera para ver la regla.
        return e.fase().topeDirecto() > 0 ? e.fase().topeDirecto() : 300 * M;
    }

    private static Item item(Ctx c) {
        String nombre = c.s("item");
        return CatalogoEnsayo.ITEMS.stream().filter(i -> i.nombre().equals(nombre)).findFirst().orElseThrow();
    }

    private static LocalDate hoy() {
        return Movimientos.hoy();
    }

    private static String numero(Ctx c) {
        return "RT-%05d-%02d".formatted(c.intento.numero(), c.azar.nextInt(100));
    }

    /** 96 hexadecimales de la semilla del intento, sin los finales que la DIAN simulada trata distinto. */
    private static String cufe(Ctx c) {
        byte[] b = new byte[48];
        c.azar.nextBytes(b);
        return HexFormat.of().formatHex(b).substring(0, 92) + "5a17";
    }

    /** Sube cada precio `permil`/1000 y, si `ruido` > 0, le suma o resta hasta `ruido` permil por ítem. */
    private static Map<String, Long> subir(Map<String, Long> precios, long permil, long ruido, SplittableRandom azar) {
        Map<String, Long> subidos = new LinkedHashMap<>();
        precios.forEach((item, precio) -> {
            long ajuste = ruido == 0 ? 0 : azar.nextLong(-ruido, ruido + 1);
            subidos.put(item, precio * (permil + ajuste) / 1000);
        });
        return subidos;
    }
}
