package com.hackcroma.analisis.infrastructure.persistence;

import com.hackcroma.analisis.AnalisisModule;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Array;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Conexión de solo lectura al data warehouse (Postgres con los datos abiertos ya limpios: schemas core y mart).
 *
 * <p>No se publica como bean {@code DataSource} ni {@code JdbcTemplate} a propósito: si lo hiciera, Spring Boot
 * dejaría de autoconfigurar la base principal (la del cupo, con Flyway y JPA). El pool se crea al primer uso, así
 * la app arranca aunque el warehouse no esté configurado o no responda; en ese caso los endpoints dan 503.
 */
@Component
@AnalisisModule
public class AnalisisDb implements DisposableBean {

    /** «C.C. 1.020.304.050» o «cédula de ciudadanía No. 52.123.456» en el texto libre de un contrato. */
    private static final Pattern DOCUMENTO = Pattern.compile(
            "(\\bC\\.?\\s?C\\b\\.?|c[eé]dula(?:\\s+de\\s+(?:ciudadan[ií]a|extranjer[ií]a))?)([\\s:#.]*(?:n[oº°.]*|n[uú]mero)?[\\s:#.]*)\\d[\\d.]{4,}\\d",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private final String url;
    private final String user;
    private final String password;
    private volatile HikariDataSource pool;
    private volatile NamedParameterJdbcTemplate jdbc;

    public AnalisisDb(@Value("${analisis.db.url:}") String url,
                      @Value("${analisis.db.username:}") String user,
                      @Value("${analisis.db.password:}") String password) {
        this.url = url;
        this.user = user;
        this.password = password;
    }

    public boolean configurada() {
        return url != null && !url.isBlank();
    }

    public List<Map<String, Object>> list(String sql, Map<String, ?> params) {
        List<Map<String, Object>> filas = jdbc().queryForList(sql, params);
        List<Map<String, Object>> salida = new ArrayList<>(filas.size());
        for (Map<String, Object> f : filas) {
            salida.add(limpiar(f));
        }
        return salida;
    }

    public Optional<Map<String, Object>> one(String sql, Map<String, ?> params) {
        List<Map<String, Object>> filas = list(sql, params);
        return filas.isEmpty() ? Optional.empty() : Optional.of(filas.get(0));
    }

    private NamedParameterJdbcTemplate jdbc() {
        if (!configurada()) {
            throw new IllegalStateException("el análisis no está configurado: falta ANALISIS_DB_URL");
        }
        if (jdbc == null) {
            synchronized (this) {
                if (jdbc == null) {
                    HikariConfig cfg = new HikariConfig();
                    cfg.setJdbcUrl(url);
                    cfg.setUsername(user);
                    cfg.setPassword(password);
                    cfg.setReadOnly(true);
                    cfg.setMaximumPoolSize(4);
                    cfg.setConnectionTimeout(4_000);
                    cfg.setPoolName("analisis");
                    cfg.setInitializationFailTimeout(-1);
                    pool = new HikariDataSource(cfg);
                    JdbcTemplate plantilla = new JdbcTemplate(pool);
                    plantilla.setQueryTimeout(15);
                    jdbc = new NamedParameterJdbcTemplate(plantilla);
                }
            }
        }
        return jdbc;
    }

    /** Fechas como ISO y arreglos de Postgres como listas, para que el JSON salga limpio. */
    private static Map<String, Object> limpiar(Map<String, Object> fila) {
        Map<String, Object> out = new LinkedHashMap<>();
        fila.forEach((k, v) -> out.put(k, k.equals("objeto") && v instanceof String s ? taparDocumento(s) : valor(v)));
        return out;
    }

    /** Algunas entidades escriben la cédula del contratista en el objeto. ponytail: el nombre no se tapa, no hay cómo reconocerlo. */
    public static String taparDocumento(String texto) {
        return DOCUMENTO.matcher(texto).replaceAll("$1$2[documento tapado]");
    }

    private static Object valor(Object v) {
        if (v instanceof java.sql.Date d) {
            return d.toLocalDate().toString();
        }
        if (v instanceof java.sql.Timestamp t) {
            return t.toInstant().toString();
        }
        if (v instanceof Array a) {
            try {
                return Arrays.asList((Object[]) a.getArray());
            } catch (SQLException e) {
                return null;
            }
        }
        // jsonb/interval llegan como PGobject (driver en scope runtime): su toString es el valor.
        if (v != null && v.getClass().getSimpleName().equals("PGobject")) {
            return v.toString();
        }
        return v;
    }

    @Override
    public void destroy() {
        if (pool != null) {
            pool.close();
        }
    }
}
