package com.hackcroma.asistente.application;

import static com.hackcroma.shared.Movimientos.pesos;

import com.hackcroma.ai.AiModule;
import com.hackcroma.alertas.application.AlertaService;
import com.hackcroma.alertas.domain.Alerta;
import com.hackcroma.asistente.domain.Contexto;
import com.hackcroma.cupo.application.CupoService;
import com.hackcroma.cupo.domain.Asignacion;
import com.hackcroma.cupo.domain.Cuadre;
import com.hackcroma.cupo.domain.Rubro;
import com.hackcroma.facturas.application.FacturaService;
import com.hackcroma.facturas.domain.Factura;
import com.hackcroma.proveedores.application.ProveedorService;
import com.hackcroma.proveedores.domain.Proveedor;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * El estado de la emergencia en unos pocos KB de texto: cuadre de rubros, contratos, actores, alertas abiertas,
 * proveedores y facturas sin pagar. Se arma en cada pregunta con los servicios de lectura: los datos
 * cambian a cada rato y son pocos. Las listas largas se recortan y lo dice, para que el modelo no
 * crea que lo que falta no existe.
 */
@Service
@AiModule
public class ContextoEmergencia implements Contexto {

    static final int MAXIMO = 14_000;
    private static final int POR_LISTA = 10;
    /** ponytail: con más contratos, los de menor valor no se ven; si hace falta, buscar los que nombra la pregunta. */
    private static final int CONTRATOS = 40;
    private static final int EVIDENCIA = 140;

    private final CupoService cupo;
    private final AlertaService alertas;
    private final ProveedorService proveedores;
    private final FacturaService facturas;

    public ContextoEmergencia(CupoService cupo, AlertaService alertas, ProveedorService proveedores,
                              FacturaService facturas) {
        this.cupo = cupo;
        this.alertas = alertas;
        this.proveedores = proveedores;
        this.facturas = facturas;
    }

    @Override
    public String resumen() {
        StringBuilder s = new StringBuilder();
        rubros(s, cupo.cuadre());
        contratos(s, cupo.asignaciones());
        actores(s, cupo.actores());
        alertas(s, alertas.listar().stream().filter(a -> "abierta".equals(a.estado())).toList());
        proveedores(s, proveedores.listar());
        facturas(s, facturas.listar());
        return recortar(s.toString());
    }

    private static void rubros(StringBuilder s, Cuadre c) {
        s.append("CUPO: la emergencia tiene ").append(pesos(c.total()))
                .append(" comprometidos y verificados por los actores. Reserva sin repartir entre rubros: ")
                .append(porcentaje(c.reservaPb())).append(".\n");
        if (c.rubros().isEmpty()) {
            s.append("RUBROS: ninguno creado.\n");
            return;
        }
        s.append("Cupo disponible para contratar, sumando los rubros: ")
                .append(pesos(c.rubros().stream().mapToLong(Rubro::disponible).sum())).append(".\n");
        s.append("RUBROS (porcentaje | tope | asignado | disponible | facturado | pagado):\n");
        for (Rubro r : c.rubros()) {
            s.append("- ").append(r.nombre()).append(": ").append(porcentaje(r.porcentajePb()))
                    .append(" | ").append(pesos(r.tope())).append(" | ").append(pesos(r.asignado()))
                    .append(" | ").append(pesos(r.disponible())).append(" | ").append(pesos(r.facturado()))
                    .append(" | ").append(pesos(r.pagado()));
            if (r.excedente() > 0) {
                s.append(" | excedido en ").append(pesos(r.excedente()));
            }
            s.append('\n');
        }
    }

    private static void contratos(StringBuilder s, List<Asignacion> todos) {
        s.append("CONTRATOS: ").append(todos.size()).append(cuenta(todos, Asignacion::estado))
                .append(". Por contrato: qué se compra | municipio | proveedor | valor | estado. Solo el aceptado quedó en firme\n");
        // Primero los que piden atención, que son los que se preguntan; luego los de más plata.
        List<Asignacion> orden = todos.stream().sorted(Comparator.comparing(Asignacion::activa)
                .thenComparing(Asignacion::valor, Comparator.reverseOrder())).toList();
        lista(s, orden, CONTRATOS, a -> "#%d %s | %s | %s | %s | %s%s".formatted(a.id(), corto(a.item()), a.municipio(),
                a.proveedor(), pesos(a.valor()), a.estado(), a.regla() == null ? "" : ", regla " + a.regla()));
    }

    /** « (aceptada 4, bloqueada 1)», o nada si la lista está vacía. */
    private static <T> String cuenta(List<T> items, Function<T, String> estado) {
        return items.isEmpty() ? "" : items.stream()
                .collect(Collectors.groupingBy(estado, TreeMap::new, Collectors.counting())).entrySet().stream()
                .map(e -> e.getKey() + " " + e.getValue()).collect(Collectors.joining(", ", " (", ")"));
    }

    private static void actores(StringBuilder s, List<Map<String, Object>> actores) {
        s.append("ACTORES (tipo | comprometido verificado | asignado): ").append(actores.size()).append('\n');
        lista(s, actores, a -> "%s: %s | %s | %s".formatted(a.get("nombre"), a.get("tipo"),
                pesos(((Number) a.get("comprometido")).longValue()), pesos(((Number) a.get("asignado")).longValue())));
    }

    private static void alertas(StringBuilder s, List<Alerta> abiertas) {
        s.append("ALERTAS ABIERTAS, todavía sin resolver (cada una la resuelve el supervisor con una justificación): ").append(abiertas.size()).append('\n');
        lista(s, abiertas, a -> "#%d %s sobre %s: %s".formatted(a.id(), a.tipo(), a.sobre(), corto(a.evidencia())));
    }

    private static void proveedores(StringBuilder s, List<Proveedor> todos) {
        s.append("PROVEEDORES: ").append(todos.size()).append(cuenta(todos, Proveedor::estado)).append(". Por proveedor: estado | asignado | monto máximo\n");
        // Primero los que piden atención y los que tienen plata asignada: con muchos, son los que importan.
        List<Proveedor> orden = todos.stream().sorted(Comparator
                .comparing((Proveedor p) -> "aprobado".equals(p.estado()))
                .thenComparing(Proveedor::asignado, Comparator.reverseOrder())).toList();
        lista(s, orden, p -> "%s (NIT %s): %s | %s | %s".formatted(p.razonSocial(), p.nit(), p.estado(),
                pesos(p.asignado()), p.montoMaximo() == null ? "sin máximo propio" : pesos(p.montoMaximo())));
    }

    private void facturas(StringBuilder s, List<Factura> todas) {
        List<Factura> pendientes = todas.stream()
                .filter(f -> !f.estado().equals("pagada") && !f.estado().equals("rechazada")).toList();
        long pagadas = todas.stream().filter(f -> f.estado().equals("pagada")).count();
        Map<Long, Asignacion> asignaciones = pendientes.isEmpty() ? Map.of()
                : cupo.asignaciones().stream().collect(Collectors.toMap(Asignacion::id, Function.identity()));
        s.append("FACTURAS: ").append(pagadas).append(" pagadas; sin pagar: ").append(pendientes.size())
                .append(". Por factura: proveedor | total | estado | qué falta (quién)\n");
        lista(s, pendientes, f -> {
            Asignacion a = asignaciones.get(f.asignacionId());
            String pend = f.estado().equals("bloqueada") ? "pago frenado: el control la bloqueó, regla " + f.regla()
                    : f.pendientes().isEmpty() ? "nada, lista para pagar"
                    : "pago frenado: " + f.pendientes().stream().map(p -> p.motivo() + " (" + p.responsable() + ", " + p.dias() + " días)")
                            .collect(Collectors.joining("; "));
            return "#%d %s, %s: %s | %s | %s".formatted(f.id(), f.numero(), a == null ? "?" : a.proveedor() + ", " + a.item(),
                    pesos(f.total()), f.estado(), pend);
        });
    }

    private static <T> void lista(StringBuilder s, List<T> items, Function<T, String> linea) {
        lista(s, items, POR_LISTA, linea);
    }

    private static <T> void lista(StringBuilder s, List<T> items, int maximo, Function<T, String> linea) {
        items.stream().limit(maximo).forEach(i -> s.append("- ").append(linea.apply(i)).append('\n'));
        if (items.size() > maximo) {
            s.append("- (y ").append(items.size() - maximo).append(" más que no caben aquí)\n");
        }
    }

    static String porcentaje(int pb) {
        return BigDecimal.valueOf(pb).movePointLeft(2).stripTrailingZeros().toPlainString().replace('.', ',') + " %";
    }

    private static String corto(String texto) {
        if (texto == null) {
            return "";
        }
        String una = texto.replaceAll("\\s+", " ").strip();
        return una.length() <= EVIDENCIA ? una : una.substring(0, EVIDENCIA - 1) + "…";
    }

    /** Corta en el último renglón entero para no dejar una cifra a medias. */
    static String recortar(String texto) {
        if (texto.length() <= MAXIMO) {
            return texto;
        }
        String aviso = "\n(recortado: hay más datos que no caben aquí)\n";
        int corte = texto.lastIndexOf('\n', MAXIMO - aviso.length());
        return texto.substring(0, Math.max(corte, 0)) + aviso;
    }
}
