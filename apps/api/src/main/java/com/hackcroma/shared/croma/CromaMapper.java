package com.hackcroma.shared.croma;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import tools.jackson.databind.JsonNode;

/**
 * Todo lo que se lee de las respuestas de Croma está aquí, para cambiarlo en un solo lugar si el formato cambia.
 * Recibe el `data` de la respuesta. Formato tomado de docs.usecroma.com y su OpenAPI (12 de diciembre de 2026):
 *
 * <ul>
 *   <li>DIAN: {@code found}, {@code validations[] {name, result, detail}}, {@code events[] {code, name, description}}.
 *       No hay un campo de estado: la anulación se deduce (supuesto) de una validación o un evento que la mencione.</li>
 *   <li>RUES: {@code found}, {@code entity.registration_date} (fecha de matrícula, aaaa-mm-dd).</li>
 *   <li>Procuraduría: {@code found}, {@code has_records}, {@code records[]}.</li>
 * </ul>
 */
public final class CromaMapper {

    private CromaMapper() {
    }

    /** Lo que dice la DIAN de una factura. `eventos` son los códigos RADIAN de tres dígitos. */
    public record Dian(boolean encontrada, boolean anulada, Set<String> eventos) {
    }

    public static Dian dian(JsonNode data) {
        Set<String> eventos = new TreeSet<>();
        boolean anulada = false;
        for (JsonNode e : data.path("events")) {
            String codigo = codigo(e.path("code"));
            if (codigo != null) {
                eventos.add(codigo);
            }
            anulada |= mencionaAnulacion(e.path("name").asString("")) || mencionaAnulacion(e.path("description").asString(""));
        }
        for (JsonNode v : data.path("validations")) {
            anulada |= mencionaAnulacion(v.path("name").asString("")) || mencionaAnulacion(v.path("detail").asString(""))
                    || mencionaAnulacion(v.path("result").asString(""));
        }
        return new Dian(data.path("found").asBoolean(false), anulada, eventos);
    }

    /** Fecha de matrícula en el RUES. Vacío si no está la empresa o no trae fecha. */
    public static Optional<LocalDate> matricula(JsonNode data) {
        if (!data.path("found").asBoolean(true)) {
            return Optional.empty();
        }
        JsonNode entidad = data.path("entity");
        String fecha = entidad.path("registration_date").asString("");
        if (fecha.length() < 10) {
            return Optional.empty();
        }
        try {
            return Optional.of(LocalDate.parse(fecha.substring(0, 10)));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    /** Antecedentes en la Procuraduría: cuántos registros trae. Con `has_records` y sin detalle, cuenta uno. */
    public static int antecedentes(JsonNode data) {
        if (!data.path("found").asBoolean(true) || !data.path("has_records").asBoolean(false)) {
            return 0;
        }
        return Math.max(1, data.path("records").size());
    }

    /** "37", 37 o "037 · Endoso…" quedan en "037". */
    private static String codigo(JsonNode nodo) {
        String digitos = nodo.asString("").replaceAll("^\\D*(\\d{1,3}).*$", "$1");
        if (!digitos.matches("\\d{1,3}")) {
            return null;
        }
        return "%03d".formatted(Integer.parseInt(digitos));
    }

    private static boolean mencionaAnulacion(String texto) {
        String t = texto.toLowerCase(Locale.ROOT);
        // "No anulada" o "sin anular" dicen lo contrario: una factura buena nunca se frena por una palabra.
        if (t.matches(".*\\b(no|sin)\\s+(est[aá]\\s+)?anula.*")) {
            return false;
        }
        return t.contains("anulad") || t.contains("anulación") || t.contains("anulacion");
    }
}
