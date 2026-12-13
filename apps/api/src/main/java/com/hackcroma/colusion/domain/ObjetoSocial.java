package com.hackcroma.colusion.domain;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * ¿La actividad económica registrada (CIIU Rev. 4 A.C.) tiene que ver con lo que la empresa vende (segmento UNSPSC, los
 * dos primeros dígitos del código)? Por ejemplo, una empresa de software que vende tanques de agua.
 *
 * <p>Es <b>conservadora</b> a propósito: solo marca los descuadres claros y en la duda calla.
 * <ul>
 *   <li>Solo se evalúan las divisiones CIIU de {@link #COMPATIBLES}: servicios muy especializados (software, finanzas,
 *       jurídicas, publicidad, salud, educación, arte…). El comercio (45-47), la industria, la construcción, el
 *       transporte, las ONG (94) y cualquier división que no esté en la tabla nunca se marcan: pueden vender casi de todo.</li>
 *   <li>Solo se evalúan los segmentos UNSPSC de {@link #EVALUABLES}: bienes físicos, obras y servicios operativos. Los de
 *       tecnología, oficina, publicaciones y servicios profesionales (43-45, 55, 60, 80-95) no se marcan nunca.</li>
 *   <li>Hay descuadre si la división está en la tabla, el segmento es evaluable y no está entre los compatibles.</li>
 * </ul>
 * La tabla es nuestra, no oficial: se ajusta con casos reales. Es una señal para revisar, no una prueba.
 */
public final class ObjetoSocial {

    /** División CIIU (dos dígitos) → segmentos UNSPSC evaluables que sí le corresponden. */
    static final Map<String, Set<String>> COMPATIBLES = Map.ofEntries(
            Map.entry("58", Set.of()),                                  // edición
            Map.entry("59", Set.of("52")),                              // cine, video y televisión
            Map.entry("60", Set.of("52")),                              // radio y televisión
            Map.entry("62", Set.of("26", "52")),                        // software y consultoría informática
            Map.entry("63", Set.of("26", "52")),                        // servicios de información
            Map.entry("64", Set.of()),                                  // servicios financieros
            Map.entry("65", Set.of()),                                  // seguros
            Map.entry("66", Set.of()),                                  // auxiliares financieras
            Map.entry("68", Set.of("72")),                              // inmobiliarias
            Map.entry("69", Set.of()),                                  // jurídicas y contables
            Map.entry("70", Set.of()),                                  // consultoría de gestión
            Map.entry("73", Set.of("53")),                              // publicidad (camisetas, material POP)
            Map.entry("75", Set.of("10", "42", "51", "70")),            // veterinarias
            Map.entry("79", Set.of("78")),                              // agencias de viajes
            Map.entry("85", Set.of()),                                  // educación
            Map.entry("86", Set.of("41", "42", "47", "51", "53")),      // salud humana
            Map.entry("90", Set.of()),                                  // actividades artísticas
            Map.entry("91", Set.of()),                                  // bibliotecas, archivos y museos
            Map.entry("92", Set.of()),                                  // juegos de azar
            Map.entry("93", Set.of()));                                 // deportes y recreación

    /** Segmentos UNSPSC que se evalúan, con un nombre corto para la evidencia. */
    static final Map<String, String> EVALUABLES = Map.ofEntries(
            Map.entry("10", "material vegetal y animal vivo"),
            Map.entry("11", "minerales y fibras"),
            Map.entry("12", "químicos"),
            Map.entry("13", "resinas y cauchos"),
            Map.entry("15", "combustibles y lubricantes"),
            Map.entry("20", "maquinaria de minería"),
            Map.entry("21", "maquinaria agrícola"),
            Map.entry("22", "maquinaria de construcción"),
            Map.entry("23", "maquinaria industrial"),
            Map.entry("24", "contenedores, tanques y manejo de materiales"),
            Map.entry("25", "vehículos"),
            Map.entry("26", "generación de energía"),
            Map.entry("27", "herramientas"),
            Map.entry("30", "materiales de construcción"),
            Map.entry("31", "componentes de manufactura"),
            Map.entry("40", "tubería, bombas y filtros"),
            Map.entry("41", "equipo de laboratorio"),
            Map.entry("42", "equipo médico"),
            Map.entry("46", "equipos de seguridad y rescate"),
            Map.entry("47", "equipos de limpieza"),
            Map.entry("48", "equipos de cocina y servicios"),
            Map.entry("50", "alimentos y bebidas"),
            Map.entry("51", "medicamentos"),
            Map.entry("52", "electrodomésticos"),
            Map.entry("53", "ropa, calzado y aseo personal"),
            Map.entry("56", "muebles"),
            Map.entry("70", "servicios agrícolas"),
            Map.entry("71", "servicios de minería"),
            Map.entry("72", "obras de construcción"),
            Map.entry("73", "servicios de producción industrial"),
            Map.entry("76", "aseo y manejo de residuos"),
            Map.entry("77", "servicios ambientales"),
            Map.entry("78", "transporte y almacenamiento"));

    private static final Map<String, String> DIVISIONES = Map.ofEntries(
            Map.entry("58", "edición"), Map.entry("59", "cine, video y televisión"), Map.entry("60", "radio y televisión"),
            Map.entry("62", "desarrollo de software y consultoría informática"), Map.entry("63", "servicios de información"),
            Map.entry("64", "servicios financieros"), Map.entry("65", "seguros"), Map.entry("66", "actividades financieras auxiliares"),
            Map.entry("68", "actividades inmobiliarias"), Map.entry("69", "actividades jurídicas y contables"),
            Map.entry("70", "consultoría de gestión"), Map.entry("73", "publicidad y estudios de mercado"),
            Map.entry("75", "actividades veterinarias"), Map.entry("79", "agencias de viajes"), Map.entry("85", "educación"),
            Map.entry("86", "salud humana"), Map.entry("90", "actividades artísticas"),
            Map.entry("91", "bibliotecas, archivos y museos"), Map.entry("92", "juegos de azar"),
            Map.entry("93", "deportes y recreación"), Map.entry("36", "captación y distribución de agua"),
            Map.entry("41", "construcción de edificios"), Map.entry("42", "obras de ingeniería civil"),
            Map.entry("43", "obras especializadas de construcción"), Map.entry("46", "comercio al por mayor"),
            Map.entry("47", "comercio al por menor"), Map.entry("56", "restaurantes y servicios de comida"));

    private ObjetoSocial() {
    }

    /**
     * La evidencia si la actividad `ciiu` (cuatro dígitos) claramente no corresponde al segmento UNSPSC `segmento` (dos
     * dígitos, o un código más largo del que se toman los dos primeros). Vacío si corresponde o si no se puede decir.
     */
    public static Optional<String> descuadre(String ciiu, String segmento) {
        if (ciiu == null || !ciiu.matches("\\d{4}") || segmento == null || !segmento.matches("\\d{2,8}")) {
            return Optional.empty();
        }
        String division = ciiu.substring(0, 2);
        String seg = segmento.substring(0, 2);
        Set<String> compatibles = COMPATIBLES.get(division);
        if (compatibles == null || !EVALUABLES.containsKey(seg) || compatibles.contains(seg)) {
            return Optional.empty();
        }
        return Optional.of("Su actividad registrada (CIIU %s: %s) no corresponde a lo que vende (UNSPSC %s: %s)."
                .formatted(ciiu, DIVISIONES.get(division), seg, EVALUABLES.get(seg)));
    }

    /** Nombre corto de la actividad para mostrar: la división si la conocemos, si no la sección CIIU. */
    public static String actividad(String ciiu) {
        if (ciiu == null || !ciiu.matches("\\d{4}")) {
            return null;
        }
        String division = ciiu.substring(0, 2);
        return DIVISIONES.getOrDefault(division, seccion(Integer.parseInt(division)));
    }

    private static String seccion(int d) {
        if (d <= 3) return "agropecuario, silvicultura y pesca";
        if (d <= 9) return "minas y canteras";
        if (d <= 33) return "industria manufacturera";
        if (d == 35) return "electricidad y gas";
        if (d <= 39) return "agua, saneamiento y residuos";
        if (d <= 43) return "construcción";
        if (d <= 47) return "comercio";
        if (d <= 53) return "transporte y almacenamiento";
        if (d <= 56) return "alojamiento y comida";
        if (d <= 63) return "información y comunicaciones";
        if (d <= 66) return "financieras y seguros";
        if (d == 68) return "inmobiliarias";
        if (d <= 75) return "profesionales, científicas y técnicas";
        if (d <= 82) return "servicios administrativos y de apoyo";
        if (d == 84) return "administración pública";
        if (d == 85) return "educación";
        if (d <= 88) return "salud y asistencia social";
        if (d <= 93) return "arte, entretenimiento y recreación";
        if (d <= 96) return "otros servicios";
        return "otras actividades";
    }
}
