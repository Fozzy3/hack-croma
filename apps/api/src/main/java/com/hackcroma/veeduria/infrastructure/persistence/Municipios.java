package com.hackcroma.veeduria.infrastructure.persistence;

import com.hackcroma.veeduria.VeeduriaModule;
import com.hackcroma.veeduria.domain.TipoReporte;
import com.hackcroma.veeduria.domain.Ubicacion;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * De coordenadas o de un nombre al municipio.
 *
 * <ol>
 *   <li><b>Polígono</b>: si {@code geo_features} tiene los límites municipales (categoría {@code municipio},
 *   con {@code departamento} en las propiedades), PostGIS dice en cuál cae el punto.</li>
 *   <li><b>Centro más cercano</b>: si no hay polígonos (hoy no vienen en el repo), el municipio cuyo centro
 *   DIVIPOLA está más cerca, hasta {@link #MAXIMO_KM}. Puede fallar en los bordes: se guarda como tal.</li>
 * </ol>
 *
 * La lista de centros es la misma de la web (`apps/web/public/municipios.json`, DIVIPOLA en datos.gov.co).
 */
@Component
@VeeduriaModule
public class Municipios {

    /** Un municipio grande de Colombia mide unos 40 km de lado; más lejos de cualquier centro, no se adivina. */
    static final double MAXIMO_KM = 35;

    private final JdbcTemplate jdbc;
    private final List<Centro> centros;

    public Municipios(JdbcTemplate jdbc, ObjectMapper json) throws IOException {
        this.jdbc = jdbc;
        List<Centro> lista = new ArrayList<>();
        try (InputStream in = new ClassPathResource("veeduria/municipios.json").getInputStream()) {
            for (JsonNode m : json.readTree(in)) {
                lista.add(new Centro(m.get(0).asString(), m.get(1).asString(), m.get(2).asDouble(), m.get(3).asDouble()));
            }
        }
        this.centros = List.copyOf(lista);
    }

    public Optional<Ubicacion> porPunto(double lat, double lon) {
        if (lat < -90 || lat > 90 || lon < -180 || lon > 180) {
            throw new IllegalArgumentException("coordenadas fuera de rango");
        }
        return porPoligono(lat, lon).or(() -> porCentro(lat, lon));
    }

    Optional<Ubicacion> porPoligono(double lat, double lon) {
        try {
            return jdbc.query("""
                            SELECT name, COALESCE(properties->>'departamento', '') AS departamento,
                                   ST_Y(ST_PointOnSurface(geom)) AS lat, ST_X(ST_PointOnSurface(geom)) AS lon
                            FROM geo_features
                            WHERE category = 'municipio' AND ST_Covers(geom, ST_SetSRID(ST_MakePoint(?, ?), 4326))
                            ORDER BY ST_Area(geom) LIMIT 1""",
                    (rs, n) -> new Ubicacion(rs.getString("name"), rs.getString("departamento"),
                            rs.getDouble("lat"), rs.getDouble("lon"), Ubicacion.POLIGONO), lon, lat)
                    .stream().findFirst();
        } catch (DataAccessException e) {
            return Optional.empty();   // sin PostGIS o sin la tabla: sigue con los centros
        }
    }

    Optional<Ubicacion> porCentro(double lat, double lon) {
        return centros.stream()
                .map(c -> new Object() {
                    final Centro centro = c;
                    final double km = distanciaKm(lat, lon, c.lat, c.lon);
                })
                .filter(x -> x.km <= MAXIMO_KM)
                .min(Comparator.comparingDouble(x -> x.km))
                .map(x -> x.centro.ubicacion(Ubicacion.CENTROIDE));
    }

    /**
     * «Pereira», «Pereira, Risaralda» o «pereira risaralda». Solo si hay una sola coincidencia: mejor
     * pedirle el departamento que abrir la alerta en otro lugar.
     */
    public Optional<Ubicacion> porNombre(String texto) {
        if (texto == null || texto.isBlank()) {
            return Optional.empty();
        }
        String[] partes = texto.split(",", 2);
        String nombre = TipoReporte.normalizar(partes[0]);
        String depto = partes.length > 1 ? TipoReporte.normalizar(partes[1]) : "";
        List<Centro> iguales = centros.stream()
                .filter(c -> c.clave.equals(nombre) && (depto.isEmpty() || c.depto.equals(depto)))
                .toList();
        if (iguales.isEmpty() && partes.length == 1) {
            // «Pereira Risaralda» sin coma: el departamento al final.
            iguales = centros.stream().filter(c -> nombre.equals(c.clave + " " + c.depto)).toList();
        }
        return iguales.size() == 1 ? Optional.of(iguales.getFirst().ubicacion(Ubicacion.DECLARADO)) : Optional.empty();
    }

    static double distanciaKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLon / 2), 2);
        return 6371 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private record Centro(String nombre, String departamento, double lat, double lon, String clave, String depto) {

        Centro(String nombre, String departamento, double lat, double lon) {
            this(nombre, departamento, lat, lon, TipoReporte.normalizar(nombre), TipoReporte.normalizar(departamento));
        }

        Ubicacion ubicacion(String resolucion) {
            return new Ubicacion(nombre, departamento, lat, lon, resolucion);
        }
    }
}
