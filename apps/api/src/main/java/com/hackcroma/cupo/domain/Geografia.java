package com.hackcroma.cupo.domain;

import com.hackcroma.shared.Parecido;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import tools.jackson.databind.ObjectMapper;

/**
 * Factor geográfico del precio: un tanque de agua puesto en una vereda de Bojayá cuesta más que en Cali,
 * y la banda plana de la Tienda Virtual lo castigaría igual. Determinista: mismos datos y parámetros, mismo factor.
 *
 * <pre>
 * exceso_hub  = max(0, km_al_hub_más_cercano − radio_hub)          (línea recta, haversine)
 * exceso_cap  = max(0, km_a_la_capital_del_departamento − radio_capital)
 * factor = 1
 *        + peso_hub     × min(exceso_hub, saturación_hub) / saturación_hub
 *        + peso_capital × min(exceso_cap, saturación_capital) / saturación_capital
 *        + peso_acceso  si el departamento es de acceso difícil
 * acotado a [1,00, tope] y redondeado a centésimas.
 * </pre>
 *
 * Con los valores por defecto (radio 60 km, saturación 540 km y peso 0,25 al hub; radio 20 km, saturación 180 km y
 * peso 0,10 a la capital; 0,25 por acceso difícil; tope 1,60): Cali 1,00; Pereira 1,05; Uribia 1,14; Turbo 1,18;
 * Tumaco 1,20; Quibdó 1,28; Bojayá 1,34; Mitú 1,49; Leticia 1,50. Los centroides salen de DIVIPOLA (datos.gov.co, gdxc-w37w), los mismos del mapa del front.
 */
public final class Geografia {

    /** Centros logísticos: de ahí sale la mercancía para el resto del país. */
    public static final List<String> HUBS = List.of("Bogotá", "Medellín", "Santiago de Cali", "Barranquilla",
            "Cartagena de Indias", "Bucaramanga");

    /**
     * Acceso difícil: sin conexión vial pavimentada continua al centro del país; la carga entra por río, mar o aire.
     * ponytail: es una lista por departamento; la categoría de ruralidad del DANE por municipio cuando haya tabla.
     */
    public static final Set<String> ACCESO_DIFICIL = Set.of("Chocó", "Amazonas", "Vaupés", "Guainía", "Vichada", "Guaviare",
            "Archipiélago de San Andrés, Providencia y Santa Catalina");

    private static final Map<String, String> CAPITALES = Map.ofEntries(
            Map.entry("Amazonas", "Leticia"), Map.entry("Antioquia", "Medellín"), Map.entry("Arauca", "Arauca"),
            Map.entry("Archipiélago de San Andrés, Providencia y Santa Catalina", "San Andrés"),
            Map.entry("Atlántico", "Barranquilla"), Map.entry("Bogotá D.C.", "Bogotá"), Map.entry("Bolívar", "Cartagena de Indias"),
            Map.entry("Boyacá", "Tunja"), Map.entry("Caldas", "Manizales"), Map.entry("Caquetá", "Florencia"),
            Map.entry("Casanare", "Yopal"), Map.entry("Cauca", "Popayán"), Map.entry("Cesar", "Valledupar"),
            Map.entry("Chocó", "Quibdó"), Map.entry("Cundinamarca", "Bogotá"), Map.entry("Córdoba", "Montería"),
            Map.entry("Guainía", "Inírida"), Map.entry("Guaviare", "San José del Guaviare"), Map.entry("Huila", "Neiva"),
            Map.entry("La Guajira", "Riohacha"), Map.entry("Magdalena", "Santa Marta"), Map.entry("Meta", "Villavicencio"),
            Map.entry("Nariño", "Pasto"), Map.entry("Norte de Santander", "San José de Cúcuta"), Map.entry("Putumayo", "Mocoa"),
            Map.entry("Quindío", "Armenia"), Map.entry("Risaralda", "Pereira"), Map.entry("Santander", "Bucaramanga"),
            Map.entry("Sucre", "Sincelejo"), Map.entry("Tolima", "Ibagué"), Map.entry("Valle del Cauca", "Santiago de Cali"),
            Map.entry("Vaupés", "Mitú"), Map.entry("Vichada", "Puerto Carreño"));

    /** Los valores por defecto están arriba; en la app se cambian en application.yml (`app.factor-geografico`). */
    public record Parametros(double radioHubKm, double saturacionHubKm, double pesoHub, double radioCapitalKm,
                             double saturacionCapitalKm, double pesoCapital, double pesoAcceso, double tope) {

        public static final Parametros POR_DEFECTO = new Parametros(60, 540, 0.25, 20, 180, 0.10, 0.25, 1.60);

        public Parametros {
            if (tope < 1 || saturacionHubKm <= 0 || saturacionCapitalKm <= 0 || pesoHub < 0 || pesoCapital < 0 || pesoAcceso < 0) {
                throw new IllegalArgumentException("parámetros del factor geográfico inválidos");
            }
        }
    }

    public record Municipio(String nombre, String departamento, double lat, double lon) {
    }

    /** `tramo`: conectado, intermedio, lejano o acceso difícil. `razon` explica el número para la alerta. */
    public record Factor(String municipio, String departamento, double factor, String hub, long kmHub, String capital,
                         long kmCapital, boolean accesoDificil, String tramo, String razon) {
    }

    private static final double RADIO_TIERRA_KM = 6371.0;
    private static volatile Parametros parametros = Parametros.POR_DEFECTO;
    private static volatile List<Indexado> indice;

    private record Indexado(Municipio m, String nombre, String departamento) {
    }

    private Geografia() {
    }

    public static void configurar(Parametros nuevos) {
        parametros = nuevos;
    }

    public static Parametros parametros() {
        return parametros;
    }

    public static double km(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLon / 2), 2);
        return 2 * RADIO_TIERRA_KM * Math.asin(Math.sqrt(a));
    }

    /** «Bojayá», «Bojayá, Chocó» o «Cali». Vacío si no se ubica uno solo: mejor sin factor que con el de otro sitio. */
    public static Optional<Factor> factor(String municipio) {
        return ubicar(municipio).map(Geografia::factor);
    }

    public static Factor factor(Municipio m) {
        Parametros p = parametros;
        Municipio hub = HUBS.stream().map(Geografia::exacto)
                .min(Comparator.comparingDouble(h -> km(m.lat(), m.lon(), h.lat(), h.lon()))).orElseThrow();
        Municipio capital = exacto(CAPITALES.get(m.departamento()), m.departamento());
        double kmHub = km(m.lat(), m.lon(), hub.lat(), hub.lon());
        double kmCapital = km(m.lat(), m.lon(), capital.lat(), capital.lon());
        boolean dificil = ACCESO_DIFICIL.contains(m.departamento());

        double crudo = 1
                + p.pesoHub() * Math.min(Math.max(0, kmHub - p.radioHubKm()), p.saturacionHubKm()) / p.saturacionHubKm()
                + p.pesoCapital() * Math.min(Math.max(0, kmCapital - p.radioCapitalKm()), p.saturacionCapitalKm()) / p.saturacionCapitalKm()
                + (dificil ? p.pesoAcceso() : 0);
        double factor = Math.round(Math.min(Math.max(crudo, 1.0), p.tope()) * 100) / 100.0;

        String tramo = dificil ? "acceso difícil"
                : kmHub <= p.radioHubKm() ? "conectado"
                : kmHub > 300 || kmCapital > 100 ? "lejano" : "intermedio";
        StringBuilder razon = new StringBuilder(kmHub <= p.radioHubKm()
                ? "a %d km de %s, centro logístico".formatted(Math.round(kmHub), hub.nombre())
                : "a %d km en línea recta de %s, el centro logístico más cercano".formatted(Math.round(kmHub), hub.nombre()));
        if (!capital.nombre().equals(m.nombre())) {
            razon.append("; a %d km de %s, capital de %s".formatted(Math.round(kmCapital), capital.nombre(), m.departamento()));
        }
        if (dificil) {
            razon.append("; %s es de acceso difícil (la carga entra por río, mar o aire)".formatted(m.departamento()));
        }
        return new Factor(m.nombre(), m.departamento(), factor, hub.nombre(), Math.round(kmHub), capital.nombre(),
                Math.round(kmCapital), dificil, tramo, razon.toString());
    }

    /** Mismo criterio que `ubicador` del front (core/municipios.ts). */
    public static Optional<Municipio> ubicar(String texto) {
        if (texto == null || texto.isBlank()) {
            return Optional.empty();
        }
        String[] partes = texto.split(",", 2);
        String nombre = sinDc(Parecido.limpiar(partes[0]));
        String donde = partes.length > 1 ? departamento(partes[1]) : "";
        if (nombre.isEmpty()) {
            return Optional.empty();
        }
        List<Indexado> todos = indice();
        List<Indexado> candidatos = todos;
        if (!donde.isEmpty()) {
            candidatos = todos.stream().filter(i -> i.departamento().equals(donde)).toList();
            if (candidatos.isEmpty()) {
                candidatos = todos.stream().filter(i -> (" " + i.departamento() + " ").contains(" " + donde + " ")).toList();
            }
        }
        List<Indexado> iguales = candidatos.stream().filter(i -> i.nombre().equals(nombre)).toList();
        // «Cali» o «Cúcuta» frente al nombre completo de DIVIPOLA.
        List<Indexado> hallados = !iguales.isEmpty() ? iguales
                : candidatos.stream().filter(i -> (" " + i.nombre() + " ").contains(" " + nombre + " ")).toList();
        return hallados.size() == 1 ? Optional.of(hallados.getFirst().m()) : Optional.empty();
    }

    private static Municipio exacto(String nombre) {
        List<Indexado> hallados = indice().stream().filter(i -> i.m().nombre().equals(nombre)).toList();
        if (hallados.size() != 1) {
            throw new IllegalStateException("«%s» no es un municipio único en DIVIPOLA".formatted(nombre));
        }
        return hallados.getFirst().m();
    }

    private static Municipio exacto(String nombre, String departamento) {
        return indice().stream().map(Indexado::m).filter(m -> m.nombre().equals(nombre) && m.departamento().equals(departamento))
                .findFirst()
                // Cundinamarca: la capital es Bogotá, que DIVIPOLA pone en su propio distrito.
                .orElseGet(() -> exacto(nombre));
    }

    private static String departamento(String texto) {
        String limpio = Parecido.limpiar(texto);
        return limpio.contains("bogota") ? "bogota d c" : limpio;
    }

    private static String sinDc(String nombre) {
        return nombre.replaceAll("\\s*\\bd c\\b", "").strip();
    }

    private static List<Indexado> indice() {
        List<Indexado> i = indice;
        if (i == null) {
            synchronized (Geografia.class) {
                if (indice == null) {
                    indice = cargar();
                }
                i = indice;
            }
        }
        return i;
    }

    private static List<Indexado> cargar() {
        try (InputStream in = Geografia.class.getResourceAsStream("/geo/municipios.json")) {
            if (in == null) {
                throw new IllegalStateException("falta geo/municipios.json en el classpath");
            }
            List<?> filas = new ObjectMapper().readValue(in, List.class);
            return filas.stream().map(f -> (List<?>) f).map(f -> new Municipio((String) f.get(0), (String) f.get(1),
                            ((Number) f.get(2)).doubleValue(), ((Number) f.get(3)).doubleValue()))
                    .map(m -> new Indexado(m, Parecido.limpiar(m.nombre()), Parecido.limpiar(m.departamento())))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** «1,34» como lo escribe una persona en Colombia. */
    public static String decimal(double factor) {
        return String.format(Locale.of("es", "CO"), "%.2f", factor);
    }
}
