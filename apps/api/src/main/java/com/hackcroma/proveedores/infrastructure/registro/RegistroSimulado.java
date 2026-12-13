package com.hackcroma.proveedores.infrastructure.registro;

import com.hackcroma.proveedores.domain.FichaRegistro;
import com.hackcroma.proveedores.domain.Verificacion;
import com.hackcroma.shared.Huella;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Solo para la demo: las empresas ficticias (NIT 999…) no están en ninguna fuente real, así que responden desde esta
 * lista y la pantalla dice «Registro simulado». Nunca se usa con un NIT real.
 *
 * <p>Para la red de proveedores cada una trae además representante, socios y teléfono (documentos inventados, que se
 * convierten en huella al cargar: el texto nunca sale de esta clase). Cuatro forman un anillo:
 * <pre>
 *   999000001 Acueductos ──mismo representante, misma dirección── 999000002 Filtros
 *       │ mismo teléfono                                              │ socio común, mismo teléfono
 *   999000008 Tanques ──────misma dirección, socio común────────── 999000007 Software
 * </pre>
 * 999000007 se matriculó después del sismo y vende tanques con actividad de software (objeto social incoherente).
 */
public final class RegistroSimulado {

    private static final Map<String, Verificacion> FICTICIAS = Map.of(
            "999000001", simulada(14, "2012-03-01"),
            "999000002", simulada(5, "2017-06-15"),
            "999000003", simulada(21, "2009-09-09"),
            "999000004", simulada(9, "2015-01-20"),
            "999000005", simulada(0, "2026-09-20"),
            "999000006", simulada(0, "2026-10-05"),
            "999000007", simulada(0, "2026-09-01"),
            "999000008", simulada(1, "2026-08-20"));

    private static final Map<String, FichaRegistro> FICHAS = Stream.of(
            ficha("999000001", "Acueductos Ejemplo S.A.S.", "3600", "Calle 10 # 5-20", List.of("SIM-1001"), List.of(),
                    List.of("601 555 0101"), "40", "24"),
            ficha("999000002", "Filtros Ejemplo S.A.S.", "3600", "Cll 10 No. 5-20", List.of("SIM-1001"), List.of("SIM-2002"),
                    List.of("310 555 0202"), "40"),
            ficha("999000003", "Techos Ejemplo S.A.S.", "4390", "Carrera 7 # 12-34", List.of("SIM-1003"), List.of(),
                    List.of("604 555 0303"), "30", "72"),
            ficha("999000004", "Insumos Ejemplo S.A.S.", "4645", "Avenida 30 # 18-40", List.of("SIM-1004"), List.of(),
                    List.of("606 555 0404"), "42", "51"),
            ficha("999000005", "Obras Nuevas Ejemplo S.A.S.", "4210", "Calle 1 # 9-90", List.of("SIM-1005"), List.of(),
                    List.of(), "72"),
            ficha("999000006", "Suministros Veloces Ejemplo S.A.S.", "4645", "Calle 6 # 6-66", List.of("SIM-1006"), List.of(),
                    List.of()),
            ficha("999000007", "Software Ejemplo S.A.S.", "6201", "Carrera 15 # 80-12 Of. 301", List.of("SIM-3003"),
                    List.of("SIM-2002"), List.of("+57 310 555 0202"), "24"),
            ficha("999000008", "Tanques Ejemplo S.A.S.", "4290", "Cra 15 No. 80-12 Of 301", List.of("SIM-1008"),
                    List.of("SIM-3003"), List.of("(601) 555-0101"), "24", "40"))
            .collect(Collectors.toUnmodifiableMap(FichaRegistro::nit, f -> f));

    private RegistroSimulado() {
    }

    public static boolean ficticia(String nit) {
        return nit.startsWith("999");
    }

    /** Vacío si es ficticia pero no está en la lista: como si ninguna fuente respondiera. */
    public static Optional<Verificacion> consultar(String nit) {
        return Optional.ofNullable(FICTICIAS.get(nit));
    }

    /** La ficha para la red de proveedores. Vacío si no está en la lista. */
    public static Optional<FichaRegistro> ficha(String nit) {
        return Optional.ofNullable(FICHAS.get(nit));
    }

    /** Todas las fichas: con ellas se buscan las ficticias que comparten algo. */
    public static Collection<FichaRegistro> fichas() {
        return FICHAS.values();
    }

    private static Verificacion simulada(int contratos, String matricula) {
        return new Verificacion("simulado", contratos, LocalDate.parse(matricula), 0, 0, null, 0);
    }

    private static FichaRegistro ficha(String nit, String nombre, String ciiu, String direccion, List<String> representantes,
                                       List<String> socios, List<String> telefonos, String... vende) {
        return new FichaRegistro(nit, nombre, FICTICIAS.get(nit).matricula(), ciiu, direccion,
                huellas(representantes, Huella::documento), huellas(socios, Huella::documento),
                huellas(telefonos, Huella::telefono), Set.of(vende), "Registro simulado");
    }

    private static Set<String> huellas(List<String> datos, java.util.function.UnaryOperator<String> huella) {
        return datos.stream().map(huella).collect(Collectors.toSet());
    }
}
