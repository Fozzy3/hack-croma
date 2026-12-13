package com.hackcroma.beneficiarios.application;

import com.hackcroma.beneficiarios.BeneficiariosModule;
import com.hackcroma.beneficiarios.domain.Entregas.Entrada;
import com.hackcroma.beneficiarios.domain.Entregas.Lote;
import com.hackcroma.beneficiarios.domain.Entregas.Zona;
import com.hackcroma.beneficiarios.domain.Seudonimo;
import com.hackcroma.cupo.application.CupoService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Datos SINTÉTICOS para la demo: tres actores entregando en tres municipios del sismo (Risaralda).
 * Los códigos DIVIPOLA son reales; veredas, hogares, coordenadas de vereda y cédulas son inventados.
 * Las «cédulas» son números de 9 dígitos que empiezan por 9000, pasados por HMAC con {@link #SAL_DEMO}.
 *
 * Lo que debe mostrar:
 * - Pereira, vereda La Florida: 30 hogares, tres actores le dan mercado a los mismos → ayuda de más y alertas.
 * - Pereira, vereda Altagracia: 30 hogares, solo 18 mercados → ayuda de menos.
 * - Dosquebradas, El Estanquillo: 25 hogares, 25 mercados de la ONG; el kit del cooperante no es duplicado.
 * - Dosquebradas, vereda La Fría: 20 hogares, nadie entregó → sin ayuda.
 * - Santa Rosa de Cabal, Termales: mercado del cooperante y, 45 días después, de la ONG a 4 de los mismos
 *   hogares: fuera de la ventana de 30 días, no es duplicado.
 */
@Service
@BeneficiariosModule
public class DemoBeneficiarios {

    /** Pública a propósito: sirve solo para la demo y para que el formulario reproduzca un duplicado. */
    public static final String SAL_DEMO = "demo-sismo-2026-sintetica";

    private static final String PEREIRA = "66001";
    private static final String DOSQUEBRADAS = "66170";
    private static final String SANTA_ROSA = "66682";

    private final BeneficiariosService servicio;
    private final CupoService cupo;
    private final JdbcTemplate jdbc;

    public DemoBeneficiarios(BeneficiariosService servicio, CupoService cupo, JdbcTemplate jdbc) {
        this.servicio = servicio;
        this.cupo = cupo;
        this.jdbc = jdbc;
    }

    @Transactional
    public Map<String, Object> cargar(String rol) {
        BeneficiariosService.exigirRol(rol, "coordinador");
        if (Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM lote_entregas WHERE sintetico)", Boolean.class))) {
            throw new IllegalArgumentException("la demo sintética de entregas ya está cargada");
        }
        long alcaldia = actor("Alcaldía Ejemplo", "publico", rol);
        long ong = actor("Fundación Ejemplo", "ong", rol);
        long cooperante = actor("Cooperante Ejemplo", "cooperante", rol);

        zona(PEREIRA, "Pereira", "Vereda La Florida", 4.7580, -75.6140, 30, rol);
        zona(PEREIRA, "Pereira", "Vereda Altagracia", 4.7660, -75.7810, 30, rol);
        zona(DOSQUEBRADAS, "Dosquebradas", "Vereda El Estanquillo", 4.8520, -75.6580, 25, rol);
        zona(DOSQUEBRADAS, "Dosquebradas", "Vereda La Fría", 4.8700, -75.6900, 20, rol);
        zona(SANTA_ROSA, "Santa Rosa de Cabal", "Vereda Termales", 4.8510, -75.5620, 30, rol);

        LocalDate dia = LocalDate.of(2026, 9, 1);
        List<Lote> lotes = new ArrayList<>();
        // Alcaldía: mercado a toda La Florida, a 18 de Altagracia y agua a 10 hogares de Termales.
        lotes.add(lote(alcaldia, rol, List.of(
                entregas("mercado", PEREIRA, "Pereira", "Vereda La Florida", dia, 1, 30),
                entregas("mercado", PEREIRA, "Pereira", "Vereda Altagracia", dia.plusDays(2), 101, 118),
                entregas("agua", SANTA_ROSA, "Santa Rosa de Cabal", "Vereda Termales", dia.plusDays(3), 301, 310))));
        // ONG: repite mercado en La Florida (12 hogares) y cubre El Estanquillo.
        lotes.add(lote(ong, rol, List.of(
                entregas("mercado", PEREIRA, "Pereira", "Vereda La Florida", dia.plusDays(6), 1, 12),
                entregas("mercado", DOSQUEBRADAS, "Dosquebradas", "Vereda El Estanquillo", dia.plusDays(4), 201, 225))));
        // Cooperante: tercer mercado a 6 hogares de La Florida, kits en El Estanquillo y mercado en Termales.
        lotes.add(lote(cooperante, rol, List.of(
                entregas("mercado", PEREIRA, "Pereira", "Vereda La Florida", dia.plusDays(9), 1, 6),
                entregas("kit", DOSQUEBRADAS, "Dosquebradas", "Vereda El Estanquillo", dia.plusDays(5), 201, 210),
                entregas("mercado", SANTA_ROSA, "Santa Rosa de Cabal", "Vereda Termales", dia.plusDays(1), 301, 326))));
        // ONG, 45 días después en Termales: fuera de la ventana de 30 días.
        lotes.add(lote(ong, rol, List.of(
                entregas("mercado", SANTA_ROSA, "Santa Rosa de Cabal", "Vereda Termales", dia.plusDays(46), 320, 323))));

        return Map.of("sintetica", true, "lotes", lotes.size(),
                "entregas", lotes.stream().mapToInt(Lote::entregas).sum(),
                "alertas", lotes.stream().mapToInt(l -> l.alertas().size()).sum(), "sal", SAL_DEMO);
    }

    private long actor(String nombre, String tipo, String rol) {
        return jdbc.query("SELECT id FROM actor WHERE nombre = ?", (rs, n) -> rs.getLong(1), nombre).stream().findFirst()
                .orElseGet(() -> cupo.crearActor(nombre, tipo, rol));
    }

    private void zona(String divipola, String municipio, String zona, double lat, double lon, int hogares, String rol) {
        boolean existe = Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM zona_ayuda WHERE divipola = ? AND zona = ?)", Boolean.class, divipola, zona));
        if (!existe) {
            servicio.crearZona(new Zona(null, divipola, municipio, zona, lat, lon, hogares,
                    "SINTÉTICO: hogares inventados para la demo", true), rol, true);
        }
    }

    private Lote lote(long actor, String rol, List<List<Entrada>> grupos) {
        return servicio.registrar(actor, grupos.stream().flatMap(List::stream).toList(), rol, true);
    }

    /** Cédulas sintéticas 900000000 + i, para i de `desde` a `hasta`. */
    private static List<Entrada> entregas(String tipo, String divipola, String municipio, String zona, LocalDate fecha,
                                          int desde, int hasta) {
        List<Entrada> lista = new ArrayList<>();
        for (int i = desde; i <= hasta; i++) {
            lista.add(new Entrada(tipo, divipola, municipio, zona, fecha,
                    Seudonimo.calcular(SAL_DEMO, Long.toString(900_000_000L + i))));
        }
        return lista;
    }
}
