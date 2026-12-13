package com.hackcroma.beneficiarios.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Lo que entra y sale del módulo. Ningún registro de salida trae el seudónimo del hogar. */
public final class Entregas {

    public static final List<String> TIPOS = List.of("mercado", "kit", "agua", "techo", "subsidio", "albergue", "otro");

    private Entregas() {
    }

    /**
     * Una entrega. `beneficiario` es el seudónimo ya calculado. Un campo desconocido (por ejemplo
     * `cedula`) hace fallar la petición entera en vez de ignorarse callado: ver el controlador.
     */
    public record Entrada(String tipo, String divipola, String municipio, String zona, LocalDate fecha, String beneficiario) {
    }

    public record SolicitudLote(Long actorId, List<Entrada> entregas) {
    }

    public record Lote(long id, long actorId, String actor, int entregas, String huella, boolean sintetico,
                       Instant creadoEn, Boolean integro, Boolean sellado, List<Alerta> alertas) {
    }

    /** Sin seudónimos: cuántos hogares, qué ayuda, qué actores y dónde. */
    public record Alerta(long id, String tipo, long loteId, String divipola, String municipio, String tipoAyuda,
                         List<String> actores, int beneficiarios, int entregas, int ventanaDias, String estado, Instant creadaEn) {
    }

    /** Una entrega vista desde afuera: sin el seudónimo. */
    public record Registro(long id, long loteId, long actorId, String actor, String tipo, String divipola, String municipio,
                           String zona, LocalDate fecha) {
    }

    public record Zona(Long id, String divipola, String municipio, String zona, Double lat, Double lon, Integer hogares,
                       String fuente, Boolean sintetica) {
    }
}
