package com.hackcroma.colusion.domain;

import com.hackcroma.proveedores.domain.FichaRegistro;
import com.hackcroma.shared.Parecido;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Red de proveedores alrededor de una empresa, hasta dos saltos: quién comparte representante legal, socios, teléfono o
 * dirección con quién, y quién ha cotizado junto en la misma compra. Cada empresa trae sus banderas: matriculada
 * después del sismo u objeto social que no cuadra con lo que vende.
 *
 * <p>Las personas solo se comparan por huella (representantes, socios, teléfonos) y la respuesta no trae ni el dato ni la
 * huella: solo «mismo representante legal». Son señales para revisar, no pruebas.
 */
public record Red(String raiz, List<Nodo> nodos, List<Arista> aristas, List<String> fuentes, boolean recortada) {

    /** El sismo: 10 de agosto de 2026 (requerimientos.md §6). */
    public static final LocalDate SISMO = LocalDate.of(2026, 8, 10);
    static final int PROFUNDIDAD = 2;
    static final int MAXIMO_NODOS = 40;
    /** Consultas en vivo (Croma) por red, sin contar la raíz: cada una cuesta créditos y hasta 5 s. */
    static final int MAXIMO_EN_VIVO = 5;
    private static final int MINIMO_DIRECCION = 6;
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public record Bandera(String tipo, String evidencia) {
    }

    /** `nivel`: 0 la empresa consultada, 1 sus vecinas, 2 las vecinas de estas. */
    public record Nodo(String nit, String razonSocial, int nivel, LocalDate matricula, String ciiu, String actividad,
                       String fuente, List<Bandera> banderas) {
    }

    /** `tipo`: mismo_representante, socio_comun, mismo_telefono, misma_direccion o cotizan_juntas. */
    public record Vinculo(String tipo, String evidencia) {
    }

    public record Arista(String origen, String destino, List<Vinculo> vinculos) {
    }

    /** Quién cotizó junto con una empresa en las comparaciones guardadas, y cuántas veces. */
    public record Cooferente(String razonSocial, int veces) {
    }

    /** De dónde sale la red. Lanza excepción solo si nada responde; cada fuente que falla se omite. */
    public interface Fuente {

        /** `enVivo` false: solo lo que no cuesta (caché, warehouse, base propia). */
        Optional<FichaRegistro> ficha(String nit, boolean enVivo);

        /** NIT que podrían estar ligados a esta empresa: misma dirección o misma huella en alguna fuente. */
        Set<String> candidatos(FichaRegistro ficha);

        Map<String, Cooferente> cooferentes(String nit);
    }

    /**
     * Arma la red alrededor de `raiz`. `compra` es opcional: el segmento UNSPSC de lo que se está comprando ahora, para
     * comparar con la actividad de la empresa consultada.
     */
    public static Red armar(String raiz, Fuente fuente, String compra) {
        Map<String, FichaRegistro> fichas = new LinkedHashMap<>();
        Map<String, Integer> niveles = new LinkedHashMap<>();
        Map<String, Cooferente> cooferentes = fuente.cooferentes(raiz);
        FichaRegistro inicio = fuente.ficha(raiz, true).orElse(new FichaRegistro(raiz, null, null, null, null, null, null,
                null, null, "sin datos"));
        fichas.put(raiz, inicio);
        niveles.put(raiz, 0);
        Deque<String> cola = new ArrayDeque<>(List.of(raiz));
        int enVivo = 0;
        boolean recortada = false;
        while (!cola.isEmpty()) {
            String nit = cola.poll();
            int nivel = niveles.get(nit);
            if (nivel >= PROFUNDIDAD) {
                continue;
            }
            FichaRegistro actual = fichas.get(nit);
            Set<String> candidatos = new TreeSet<>(fuente.candidatos(actual));
            if (nivel == 0) {
                candidatos.addAll(cooferentes.keySet());
            }
            for (String otro : candidatos) {
                if (fichas.containsKey(otro)) {
                    continue;
                }
                if (fichas.size() >= MAXIMO_NODOS) {
                    recortada = true;
                    break;
                }
                boolean vivo = enVivo < MAXIMO_EN_VIVO;
                if (vivo) {
                    enVivo++;
                }
                FichaRegistro ficha = fuente.ficha(otro, vivo).orElse(null);
                boolean cotizo = nivel == 0 && cooferentes.containsKey(otro);
                if (ficha == null && cotizo) {
                    ficha = new FichaRegistro(otro, cooferentes.get(otro).razonSocial(), null, null, null, null, null, null, null,
                            "Comparaciones de cotizaciones");
                }
                if (ficha == null || (!cotizo && vinculos(actual, ficha).isEmpty())) {
                    continue;
                }
                fichas.put(otro, ficha);
                niveles.put(otro, nivel + 1);
                cola.add(otro);
            }
        }

        List<Nodo> nodos = new ArrayList<>();
        fichas.forEach((nit, f) -> nodos.add(new Nodo(nit, f.razonSocial(), niveles.get(nit), f.matricula(), f.ciiu(),
                ObjetoSocial.actividad(f.ciiu()), f.fuente(), banderas(f, nit.equals(raiz) ? compra : null))));
        List<Arista> aristas = new ArrayList<>();
        List<String> nits = new ArrayList<>(fichas.keySet());
        for (int i = 0; i < nits.size(); i++) {
            for (int j = i + 1; j < nits.size(); j++) {
                List<Vinculo> vinculos = new ArrayList<>(vinculos(fichas.get(nits.get(i)), fichas.get(nits.get(j))));
                String otro = nits.get(i).equals(raiz) ? nits.get(j) : null;
                if (otro != null && cooferentes.containsKey(otro)) {
                    int veces = cooferentes.get(otro).veces();
                    vinculos.add(new Vinculo("cotizan_juntas", veces == 1 ? "Cotizaron en la misma compra una vez."
                            : "Cotizaron en la misma compra %d veces.".formatted(veces)));
                }
                if (!vinculos.isEmpty()) {
                    aristas.add(new Arista(nits.get(i), nits.get(j), vinculos));
                }
            }
        }
        List<String> fuentes = fichas.values().stream().map(FichaRegistro::fuente).filter(f -> !f.equals("sin datos"))
                .flatMap(f -> List.of(f.split(" · ")).stream()).distinct().sorted().toList();
        return new Red(raiz, nodos, aristas, fuentes, recortada);
    }

    /**
     * Lo que comparten dos empresas según sus fichas. No mira si cotizaron juntas. Las personas se comparan por huella:
     * un socio de una que es representante de la otra cuenta como socio común.
     */
    public static List<Vinculo> vinculos(FichaRegistro a, FichaRegistro b) {
        if (a == null || b == null || a.nit().equals(b.nit())) {
            return List.of();
        }
        List<Vinculo> vinculos = new ArrayList<>();
        if (!Collections.disjoint(a.representantes(), b.representantes())) {
            vinculos.add(new Vinculo("mismo_representante", "Tienen el mismo representante legal."));
        }
        Set<String> personasA = new HashSet<>(a.representantes());
        personasA.addAll(a.socios());
        boolean socio = personasA.stream().anyMatch(h -> (b.socios().contains(h) || b.representantes().contains(h))
                && !(a.representantes().contains(h) && b.representantes().contains(h)));
        if (socio) {
            vinculos.add(new Vinculo("socio_comun", "Comparten un socio, o el representante de una es socio de la otra."));
        }
        if (!Collections.disjoint(a.telefonos(), b.telefonos())) {
            vinculos.add(new Vinculo("mismo_telefono", "Registran el mismo teléfono."));
        }
        String da = direccion(a.direccion());
        if (da != null && da.equals(direccion(b.direccion()))) {
            vinculos.add(new Vinculo("misma_direccion", "Registran la misma dirección."));
        }
        return vinculos;
    }

    /** Matriculada después del sismo y actividad que no cuadra con lo que vende (o con `compra`, si llega). */
    public static List<Bandera> banderas(FichaRegistro f, String compra) {
        List<Bandera> banderas = new ArrayList<>();
        if (f.matricula() != null && !f.matricula().isBefore(SISMO)) {
            banderas.add(new Bandera("creada_despues_sismo", "Se matriculó el %s, después del sismo del 10 de agosto de 2026."
                    .formatted(f.matricula().format(FECHA))));
        }
        Set<String> segmentos = new TreeSet<>(f.vende());
        if (compra != null && !compra.isBlank()) {
            segmentos.add(compra.strip());
        }
        segmentos.stream().map(s -> ObjetoSocial.descuadre(f.ciiu(), s)).flatMap(Optional::stream).findFirst()
                .ifPresent(e -> banderas.add(new Bandera("objeto_incoherente", e)));
        return banderas;
    }

    /** Normalizada; null si es tan corta que no distingue (o no hay). Los espacios se conservan: «10 5» no es «105». */
    static String direccion(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String d = Parecido.direccion(texto);
        return d.replace(" ", "").length() < MINIMO_DIRECCION ? null : d;
    }
}
