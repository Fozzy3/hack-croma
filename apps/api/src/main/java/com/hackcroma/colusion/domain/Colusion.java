package com.hackcroma.colusion.domain;

import static com.hackcroma.shared.Movimientos.texto;
import static com.hackcroma.shared.Parecido.direccion;
import static com.hackcroma.shared.Parecido.limpiar;

import com.hackcroma.proveedores.domain.Nit;
import com.hackcroma.shared.Parecido;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Compara de a pares las cotizaciones de una misma compra y busca señales de que los
 * proveedores se pusieron de acuerdo. Señala un riesgo: la decisión es de una persona.
 *
 * `nivel`: verde sin señales; amarillo con alguna; rojo si un mismo par junta dos o más.
 * Señales: misma dirección, texto copiado, precios calcados y mismo representante legal (este último
 * solo por la huella SHA-256 del documento, que nunca sale en la evidencia). La quinta, `red_vinculada`, sale del
 * registro y no de lo que trae la cotización: las dos empresas comparten representante, socio, teléfono o dirección
 * registrada (ver {@link Red}). Cuenta como una señal más del par; no repite lo que ya dijeron las otras.
 */
public record Colusion(String nivel, List<Senal> senales) {

    /** Umbrales propuestos: se ajustan cuando haya casos reales con qué calibrarlos. */
    private static final double TEXTO_COPIADO = 0.7;
    private static final double MARGEN_PRECIOS = 0.001;
    private static final int MINIMO_PALABRAS = 20;
    private static final int MINIMO_ITEMS = 3;
    private static final int MAXIMO_COTIZACIONES = 20;
    private static final int MAXIMO_TEXTO = 20_000;

    public record Senal(String tipo, List<String> proveedores, String evidencia) {
    }

    /** Lo que comparten dos empresas (por NIT) según sus registros. */
    @FunctionalInterface
    public interface Vinculos {

        Vinculos NINGUNO = (a, b) -> List.of();

        List<Red.Vinculo> entre(String nitA, String nitB);
    }

    private static final Map<String, String> EN_LA_RED = Map.of("mismo_representante", "tienen el mismo representante legal",
            "socio_comun", "comparten un socio", "mismo_telefono", "registran el mismo teléfono",
            "misma_direccion", "registran la misma dirección");

    /** Sin mirar los registros: solo lo que traen las cotizaciones. */
    public static Colusion analizar(List<Cotizacion> cotizaciones) {
        return analizar(cotizaciones, Vinculos.NINGUNO);
    }

    public static Colusion analizar(List<Cotizacion> cotizaciones, Vinculos red) {
        if (cotizaciones.size() < 2 || cotizaciones.size() > MAXIMO_COTIZACIONES) {
            throw new IllegalArgumentException("se comparan entre 2 y %d cotizaciones".formatted(MAXIMO_COTIZACIONES));
        }
        List<Lista> listas = cotizaciones.stream().map(Lista::de).toList();
        if (listas.stream().map(Lista::nit).distinct().count() < listas.size()) {
            throw new IllegalArgumentException("cada cotización debe ser de un proveedor distinto");
        }
        List<Senal> senales = new ArrayList<>();
        String nivel = "verde";
        for (int i = 0; i < listas.size(); i++) {
            for (int j = i + 1; j < listas.size(); j++) {
                List<Senal> par = comparar(listas.get(i), listas.get(j), red);
                senales.addAll(par);
                if (par.size() > 1) {
                    nivel = "rojo";
                } else if (par.size() == 1 && nivel.equals("verde")) {
                    nivel = "amarillo";
                }
            }
        }
        return new Colusion(nivel, senales);
    }

    private static List<Senal> comparar(Lista a, Lista b, Vinculos red) {
        List<String> nombres = List.of(a.nombre(), b.nombre());
        List<Senal> senales = new ArrayList<>();
        if (a.direccion().equals(b.direccion())) {
            senales.add(new Senal("misma_direccion", nombres, "Las dos empresas registran la misma dirección."));
        }
        double parecido = parecido(a.frases(), b.frases());
        if (parecido >= TEXTO_COPIADO) {
            senales.add(new Senal("texto_copiado", nombres,
                    "Las propuestas coinciden en el %.0f %% de sus frases de tres palabras.".formatted(parecido * 100)));
        }
        String precios = preciosCalcados(a, b);
        if (precios != null) {
            senales.add(new Senal("precios_calcados", nombres, precios));
        }
        if (a.representante() != null && a.representante().equals(b.representante())) {
            senales.add(new Senal("mismo_representante", nombres,
                    "Las dos empresas tienen el mismo representante legal (se comparó la huella del documento, no el número)."));
        }
        Set<String> dichas = new HashSet<>(senales.stream().map(Senal::tipo).toList());
        List<String> vinculos = red.entre(a.nit(), b.nit()).stream().map(Red.Vinculo::tipo).distinct()
                .filter(t -> EN_LA_RED.containsKey(t) && !dichas.contains(t)).map(EN_LA_RED::get).toList();
        if (!vinculos.isEmpty()) {
            String lista = vinculos.size() == 1 ? vinculos.getFirst()
                    : String.join(", ", vinculos.subList(0, vinculos.size() - 1)) + " y " + vinculos.getLast();
            senales.add(new Senal("red_vinculada", nombres, "Según el registro, las dos empresas " + lista + "."));
        }
        return senales;
    }

    private static double parecido(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return 0;
        }
        long comunes = a.stream().filter(b::contains).count();
        return (double) comunes / (a.size() + b.size() - comunes);
    }

    /** Quien cotiza de verdad no sube todos los ítems exactamente el mismo porcentaje. */
    private static String preciosCalcados(Lista a, Lista b) {
        double[] razones = a.precios().entrySet().stream().filter(p -> b.precios().containsKey(p.getKey()))
                .mapToDouble(p -> (double) b.precios().get(p.getKey()) / p.getValue()).sorted().toArray();
        if (razones.length < MINIMO_ITEMS || razones[razones.length - 1] - razones[0] > MARGEN_PRECIOS * razones[0]) {
            return null;
        }
        double razon = razones[0];
        if (Math.abs(razon - 1) <= MARGEN_PRECIOS) {
            return "Cotizan los mismos precios en %d ítems.".formatted(razones.length);
        }
        boolean subeB = razon > 1;
        return String.format(Locale.of("es", "CO"), "%s cobra %.1f %% más que %s en cada uno de los %d ítems que comparten.",
                (subeB ? b : a).nombre(), ((subeB ? razon : 1 / razon) - 1) * 100, (subeB ? a : b).nombre(), razones.length);
    }

    /** Una cotización ya revisada y lista para comparar. */
    private record Lista(String nit, String nombre, String direccion, Set<String> frases, Map<String, Long> precios,
                         String representante) {

        static Lista de(Cotizacion c) {
            if (c == null || c.precios() == null || c.precios().isEmpty()) {
                throw new IllegalArgumentException("faltan los precios de una cotización");
            }
            String propuesta = c.propuesta() == null ? "" : c.propuesta();
            if (propuesta.length() > MAXIMO_TEXTO) {
                throw new IllegalArgumentException("la propuesta pasa de %d caracteres".formatted(MAXIMO_TEXTO));
            }
            Map<String, Long> precios = new HashMap<>();
            c.precios().forEach((item, precio) -> {
                if (precio == null || precio <= 0) {
                    throw new IllegalArgumentException("cada precio debe ser mayor que cero");
                }
                if (precios.put(limpiar(item), precio) != null) {
                    throw new IllegalArgumentException("el ítem %s está repetido".formatted(item.strip()));
                }
            });
            return new Lista(Nit.normalizar(c.nit()), texto(c.razonSocial(), "la razón social"),
                    Parecido.direccion(texto(c.direccion(), "la dirección")), frases(propuesta), precios,
                    Cotizacion.huellaRepresentante(c.representante()));
        }

        private static Set<String> frases(String texto) {
            String[] palabras = limpiar(texto).split(" ");
            Set<String> frases = new HashSet<>();
            for (int i = 0; palabras.length >= MINIMO_PALABRAS && i + 2 < palabras.length; i++) {
                frases.add(palabras[i] + " " + palabras[i + 1] + " " + palabras[i + 2]);
            }
            return frases;
        }
    }
}
