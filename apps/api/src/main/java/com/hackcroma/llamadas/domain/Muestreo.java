package com.hackcroma.llamadas.domain;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * A quién se llama, sin que nadie lo escoja. Toda entrega desde `montoSiempre` va a la lista; del
 * resto, un `porcentaje` que sale de la semilla y crece con el peso de riesgo de cada entrega:
 *
 * <pre>
 *   puntaje(id) = primeros 8 hex de HMAC-SHA256(clave = semilla en hex, mensaje = id en decimal), mod 10000
 *   umbral(id)  = min(10000, porcentaje × 100 × peso(id))        (peso 1 = sin señales de riesgo)
 *   se llama si puntaje(id) &lt; umbral(id)
 * </pre>
 *
 * La semilla y los pesos se comprometen antes (el SHA-256 de la semilla y el de la lista `id:peso` quedan
 * en la cadena) y la semilla se revela después, así que se puede recalcular con openssl, sin confiar en
 * este código. Ver docs/llamada.md.
 */
public final class Muestreo {

    private static final HexFormat HEX = HexFormat.of();
    private static final SecureRandom AZAR = new SecureRandom();

    private Muestreo() {
    }

    public record Regla(long montoSiempre, int porcentaje) {
        public Regla {
            if (montoSiempre <= 0 || porcentaje < 0 || porcentaje > 100) {
                throw new IllegalArgumentException("el monto debe ser mayor que cero y el porcentaje estar entre 0 y 100");
            }
        }

        public String texto() {
            return "toda entrega desde %d pesos + %d %% del resto".formatted(montoSiempre, porcentaje);
        }
    }

    /**
     * `peso` multiplica la probabilidad de que le toque (1 = sin señales); `riesgos` dice por qué, solo para
     * mostrar: lo que cuenta para recalcular es el peso, que queda comprometido.
     */
    public record Entrega(long id, long total, int peso, List<String> riesgos) {
        public Entrega {
            if (peso < 1) {
                throw new IllegalArgumentException("el peso de riesgo es al menos 1");
            }
            riesgos = riesgos == null ? List.of() : List.copyOf(riesgos);
        }

        public Entrega(long id, long total) {
            this(id, total, 1, List.of());
        }
    }

    /** `motivo` es monto (siempre) o azar (le tocó). `umbral` es el que tuvo con su peso, en puntos de 10000. */
    public record Seleccion(long facturaId, long total, String motivo, int puntaje, int peso, int umbral) {
    }

    /** En puntos de 10000: porcentaje × 100 × peso, sin pasar de 10000 (= siempre). */
    public static int umbral(Regla regla, int peso) {
        return (int) Math.min(10_000L, (long) regla.porcentaje() * 100 * peso);
    }

    /** 32 bytes al azar, en hex. */
    public static String semilla() {
        byte[] bytes = new byte[32];
        AZAR.nextBytes(bytes);
        return HEX.formatHex(bytes);
    }

    public static String sha256(String texto) {
        try {
            return HEX.formatHex(MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public static int puntaje(String semilla, long id) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(semilla.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String hmac = HEX.formatHex(mac.doFinal(Long.toString(id).getBytes(StandardCharsets.UTF_8)));
            return (int) (Long.parseLong(hmac.substring(0, 8), 16) % 10_000);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public static List<Seleccion> seleccionar(String semilla, Regla regla, List<Entrega> entregas) {
        return entregas.stream().map(e -> {
            int p = puntaje(semilla, e.id());
            int umbral = umbral(regla, e.peso());
            String motivo = e.total() >= regla.montoSiempre() ? "monto" : p < umbral ? "azar" : null;
            return motivo == null ? null : new Seleccion(e.id(), e.total(), motivo, p, e.peso(), umbral);
        }).filter(s -> s != null).toList();
    }

    /** La huella de la lista que cubre el sorteo: una línea `id:total` por entrega, en orden. */
    public static String huellaEntregas(List<Entrega> entregas) {
        StringBuilder texto = new StringBuilder();
        entregas.forEach(e -> texto.append(e.id()).append(':').append(e.total()).append('\n'));
        return sha256(texto.toString());
    }

    /** La huella de los pesos de riesgo, congelados al comprometer: una línea `id:peso` por entrega, en orden. */
    public static String huellaPesos(List<Entrega> entregas) {
        StringBuilder texto = new StringBuilder();
        entregas.forEach(e -> texto.append(e.id()).append(':').append(e.peso()).append('\n'));
        return sha256(texto.toString());
    }

    /** La huella de lo seleccionado: los ids separados por coma. */
    public static String huellaSeleccion(List<Seleccion> seleccion) {
        return sha256(String.join(",", seleccion.stream().map(s -> Long.toString(s.facturaId())).toList()));
    }
}
