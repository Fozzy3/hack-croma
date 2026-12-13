package com.hackcroma.demo.application;

import static com.hackcroma.shared.Movimientos.pesos;

import com.hackcroma.alertas.application.AlertaService;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.cupo.application.CupoService;
import com.hackcroma.cupo.domain.Asignacion;
import com.hackcroma.cupo.domain.SolicitudAsignacion;
import com.hackcroma.demo.DemoModule;
import com.hackcroma.demo.domain.Ataque.Bloque;
import com.hackcroma.demo.domain.Ataque.Paso;
import com.hackcroma.facturas.application.FacturaService;
import com.hackcroma.facturas.domain.Factura;
import com.hackcroma.facturas.domain.SolicitudFactura;
import com.hackcroma.facturas.domain.SolicitudRecibido;
import com.hackcroma.llamadas.application.LlamadaService;
import com.hackcroma.llamadas.domain.Llamada;
import com.hackcroma.proveedores.application.ProveedorService;
import com.hackcroma.proveedores.domain.Proveedor;
import com.hackcroma.proveedores.domain.SolicitudProveedor;
import com.hackcroma.reputacion.application.ReputacionService;
import com.hackcroma.reputacion.application.ReputacionService.Informe;
import com.hackcroma.reputacion.application.ReputacionService.Limite;
import com.hackcroma.shared.Movimientos;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * En vivo, «la voz de la comunidad mueve el cupo». En un {@link Simulacro} que se revierte, un proveedor
 * con tres contratos entregados recibe tres respuestas malas de las familias (no llegó, llegó la mitad, llegó otra
 * marca). Su reputación baja de 100 a 67, su cupo máximo para el próximo contrato baja al 78 %, y el siguiente
 * contrato por encima de ese máximo se bloquea con la regla P3. Uno dentro del nuevo máximo sí pasa.
 *
 * Nada está escrito a mano: puntajes, montos, la regla, el mensaje y el bloque salen de los servicios de siempre.
 */
@Service
@DemoModule
public class VozDeLaComunidad {

    private static final long M = 1_000_000;
    private static final String COORDINADOR = "coordinador";
    private static final String ORDENADOR = "ordenador";
    private static final String SUPERVISOR = "supervisor";
    private static final String NIT = "999000001";
    private static final String ITEM = "Tanques de agua de 2.000 litros";
    private static final long PRECIO = 1_100_000;
    private static final long TANQUES = 20;

    private final Simulacro simulacro;
    private final CupoService cupo;
    private final ProveedorService proveedores;
    private final FacturaService facturas;
    private final LlamadaService llamadas;
    private final AlertaService alertas;
    private final ReputacionService reputacion;
    private final LedgerService ledger;
    private final JdbcTemplate jdbc;

    public VozDeLaComunidad(Simulacro simulacro, CupoService cupo, ProveedorService proveedores, FacturaService facturas,
                            LlamadaService llamadas, AlertaService alertas, ReputacionService reputacion,
                            LedgerService ledger, JdbcTemplate jdbc) {
        this.simulacro = simulacro;
        this.cupo = cupo;
        this.proveedores = proveedores;
        this.facturas = facturas;
        this.llamadas = llamadas;
        this.alertas = alertas;
        this.reputacion = reputacion;
        this.ledger = ledger;
        this.jdbc = jdbc;
    }

    /**
     * `bloqueado` es verdad si el contrato por encima del nuevo máximo quedó bloqueado por P3, y `cabe` si el de
     * menor valor pasó esa regla. `informe` trae la curva para dibujarla.
     */
    public record Resultado(List<Paso> pasos, int puntajeAntes, int puntajeDespues, Long maximoAntes, Long maximoDespues,
                            boolean bloqueado, boolean cabe, String regla, String mensaje, long faltante, Bloque bloque,
                            boolean cadenaIntegra, Informe informe, String escenario) {
    }

    public Resultado correr() {
        return simulacro.correr(esquema -> {
            List<Paso> pasos = new ArrayList<>();
            long entidad = cupo.crearActor("Alcaldía del Simulacro", "publico", COORDINADOR);
            cupo.verificar(cupo.comprometer(entidad, 1_000 * M, "CDP 001 del simulacro", ORDENADOR), COORDINADOR);
            long agua = cupo.crearRubro("Agua", 3000, "36,42", COORDINADOR);
            Proveedor p = proveedores.inscribir(new SolicitudProveedor(NIT, "Acueductos Ejemplo S.A.S.",
                    LocalDate.of(2012, 3, 1), "3600", "Calle Ejemplo 1", 14, true, false), ORDENADOR);
            liberar("proveedor", p.id());
            pasos.add(new Paso("preparacion", COORDINADOR, "Emergencia de simulacro: $1.000 M verificados, 30 % para Agua y "
                    + "Acueductos Ejemplo (NIT " + NIT + ")", "Lista, en una base aparte que se borra al terminar"));

            // Tres contratos entregados, cada uno con su factura, su recibido y su ronda de llamadas.
            String[] respuestas = {"no llegó nada", "llegó la mitad", "llegó otra marca"};
            List<Long> enVivo = new ArrayList<>();
            for (int i = 1; i <= 3; i++) {
                long contrato = contrato(entidad, agua, p.id(), TANQUES);
                Factura f = facturaLista(contrato, "TQ-%03d".formatted(i));
                facturas.recibir(f.id(), new SolicitudRecibido("Supervisión del contrato", Movimientos.hoy().minusDays(1),
                        TANQUES, "Acta de entrega " + i), SUPERVISOR);
                llamadas.lanzar(f.id(), new LlamadaService.Atributo("marca", "Colempaques"), SUPERVISOR);
                enVivo.add(jdbc.queryForObject(
                        "SELECT id FROM llamada WHERE factura_id = ? AND respuesta IS NULL ORDER BY id LIMIT 1", Long.class, f.id()));
            }
            Limite antes = reputacion.limite(p.id());
            pasos.add(new Paso("preparacion", ORDENADOR, "Tres contratos de %d tanques (%s cada uno), facturados y recibidos; "
                    .formatted(TANQUES, pesos(TANQUES * PRECIO)) + "el sistema llama a 5 familias por entrega",
                    "Las simuladas confirman. Reputación %d/100: %s".formatted(antes.puntaje(), antes.recortado()
                            ? "máximo " + pesos(antes.maximo()) : "sin recorte de cupo")));

            // La voz de la comunidad: tres familias sorteadas contestan en vivo.
            long porFamilia = jdbc.queryForObject("SELECT cantidad_esperada FROM llamada WHERE id = ?", Long.class, enVivo.getFirst());
            List<Llamada.Reporte> dichos = List.of(new Llamada.Reporte(null, 0L, null),
                    new Llamada.Reporte(null, porFamilia / 2, "Colempaques"),
                    new Llamada.Reporte(null, porFamilia, "Rotoplas"));
            for (int i = 0; i < 3; i++) {
                llamadas.responder(enVivo.get(i), dichos.get(i));
                pasos.add(new Paso("ataque", "beneficiario", "Una familia de la entrega TQ-%03d contesta: «%s»"
                        .formatted(i + 1, respuestas[i]), "Reputación %d/100".formatted(reputacion.puntaje(p.id()))));
            }
            Limite despues = reputacion.limite(p.id());
            pasos.add(new Paso("freno", "sistema", "El cupo se ajusta solo, antes del próximo contrato",
                    "Máximo para el próximo contrato: %s → %s (%d %% por reputación %d/100)".formatted(
                            despues.base() == null ? "-" : pesos(despues.base()),
                            despues.maximo() == null ? "sin recorte" : pesos(despues.maximo()),
                            despues.factorPb() / 100, despues.puntaje())));

            // El próximo contrato, del mismo tamaño que los anteriores, ya no cabe.
            Asignacion grande = asignar(entidad, agua, p.id(), TANQUES, "Resolución 010 del simulacro");
            String mensaje = "P3".equals(grande.regla()) ? reputacion.mensaje(p.id()) : CupoService.mensaje(String.valueOf(grande.regla()));
            Bloque bloque = bloque("%asignación #" + grande.id() + " %");
            pasos.add(new Paso("freno", ORDENADOR, "Pide otro contrato de %d tanques por %s".formatted(TANQUES, pesos(grande.valor())),
                    grande.regla() == null ? "Asignación " + grande.estado() : "Bloqueada por la regla %s: %s".formatted(grande.regla(), mensaje)));

            // Uno dentro del nuevo máximo pasa la regla.
            long cabe = despues.maximo() == null ? TANQUES : Math.max(1, despues.maximo() / PRECIO);
            Asignacion chica = asignar(entidad, agua, p.id(), cabe, "Resolución 011 del simulacro");
            pasos.add(new Paso("preparacion", ORDENADOR, "Pide %d tanques por %s, dentro del nuevo máximo".formatted(cabe, pesos(chica.valor())),
                    chica.regla() == null ? "Pasa la regla P3 (" + ("revision".equals(chica.estado()) ? "queda en revisión por otras señales" : chica.estado()) + ")"
                            : "Bloqueada por la regla " + chica.regla()));

            return new Resultado(List.copyOf(pasos), antes.puntaje(), despues.puntaje(), antes.maximo(), despues.maximo(),
                    "P3".equals(grande.regla()), chica.regla() == null, grande.regla(), mensaje,
                    grande.faltante(), bloque, ledger.verify().valid(), reputacion.informe(NIT), esquema);
        });
    }

    private Asignacion asignar(long entidad, long agua, long proveedor, long cantidad, String acto) {
        return cupo.asignar(new SolicitudAsignacion(entidad, agua, proveedor, "Pereira, Risaralda", ITEM, "unidad", cantidad,
                PRECIO, acto), ORDENADOR);
    }

    private long contrato(long entidad, long agua, long proveedor, long cantidad) {
        Asignacion a = asignar(entidad, agua, proveedor, cantidad, "Resolución 001 del simulacro");
        if ("revision".equals(a.estado())) {
            liberar("asignacion", a.id());
        }
        String estado = jdbc.queryForObject("SELECT estado FROM asignacion WHERE id = ?", String.class, a.id());
        if (!"aceptada".equals(estado)) {
            throw new IllegalStateException("el simulacro no pudo preparar el contrato: quedó " + estado);
        }
        return a.id();
    }

    private Factura facturaLista(long contrato, String numero) {
        String cufe = HexFormat.of().formatHex(Simulacro.bytes(48)).substring(0, 92) + "5a17";
        Factura f = facturas.registrar(new SolicitudFactura(contrato, NIT, numero, cufe, Movimientos.hoy().minusDays(2),
                TANQUES, PRECIO, null, null), ORDENADOR);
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

    private Bloque bloque(String contenido) {
        return jdbc.query("""
                SELECT id, content, hash FROM ledger_entries WHERE hash IS NOT NULL AND content LIKE ? ORDER BY id DESC LIMIT 1""",
                (rs, n) -> new Bloque(rs.getLong("id"), rs.getString("content"), rs.getString("hash")), contenido)
                .stream().findFirst().orElse(null);
    }
}
