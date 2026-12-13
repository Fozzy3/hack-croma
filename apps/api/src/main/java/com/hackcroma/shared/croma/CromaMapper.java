package com.hackcroma.shared.croma;

import com.hackcroma.shared.Huella;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * Todo lo que se lee de las respuestas de Croma está aquí, para cambiarlo en un solo lugar si el formato cambia.
 * Recibe el `data` de la respuesta. Formato tomado de docs.usecroma.com y su OpenAPI (12 de diciembre de 2026):
 *
 * <ul>
 *   <li>DIAN: {@code found}, {@code validations[] {name, result, detail}}, {@code events[] {code, name, description}}.
 *       No hay un campo de estado: la anulación se deduce (supuesto) de una validación o un evento que la mencione.</li>
 *   <li>RUES: {@code found}, {@code entity.registration_date} (fecha de matrícula, aaaa-mm-dd). Para la red de
 *       proveedores, {@link #rues} lee además representantes y actividad.</li>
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
        if (!data.path("found").asBoolean(true) || esPersona(data)) {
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

    /**
     * Lo del RUES que sirve para la red de proveedores. Las personas salen ya como huellas ({@link Huella}): el documento
     * y el teléfono no pasan de este método. Todo puede faltar.
     */
    public record Rues(boolean encontrada, String razonSocial, LocalDate matricula, String ciiu, String direccion,
                       Set<String> representantes, Set<String> socios, Set<String> telefonos) {

        @Override
        public String toString() {
            return "Rues[encontrada=%s, razonSocial=%s]".formatted(encontrada, razonSocial);
        }
    }

    /**
     * RUES para la red. Comprobado con respuestas reales: representantes en {@code related_parties} (por {@code role}) y
     * actividad en {@code primary_activity}. Teléfonos y direcciones llegaron vacíos, y el rol de socio no se ha visto.
     * Lo que falte queda vacío: la red sigue con lo que haya.
     */
    public static Rues rues(JsonNode data) {
        if (data == null || !data.path("found").asBoolean(true) || esPersona(data)) {
            return new Rues(false, null, null, null, null, Set.of(), Set.of(), Set.of());
        }
        JsonNode entidad = data.path("entity");
        if (entidad.isArray()) {
            entidad = entidad.path(0);
        }
        JsonNode[] donde = {entidad, data};
        Set<String> representantes = personas(donde, REPRESENTANTES);
        Set<String> socios = personas(donde, SOCIOS);
        // Los demás roles no cuentan: compartir revisor fiscal no es compartir dueño.
        for (JsonNode parte : data.path("related_parties")) {
            String rol = parte.path("role").asString("").toLowerCase(Locale.ROOT);
            String huella = Huella.documento(parte.path("document_number").asString(""));
            if (huella != null && rol.contains("representante legal")) {
                representantes.add(huella);
            } else if (huella != null && (rol.contains("socio") || rol.contains("accionista"))) {
                socios.add(huella);
            }
        }
        Set<String> telefonos = new TreeSet<>();
        for (JsonNode nodo : nodos(donde, TELEFONOS)) {
            for (String t : textos(nodo, "number", "numero", "value", "phone")) {
                // Un campo puede traer varios: "601 555 0101 / 310 555 0101".
                for (String parte : t.split("[/;,|]")) {
                    String huella = Huella.telefono(parte);
                    if (huella != null) {
                        telefonos.add(huella);
                    }
                }
            }
        }
        String ciiu = null;
        for (JsonNode nodo : nodos(donde, CIIU)) {
            for (String t : textos(nodo, "code", "codigo", "ciiu", "id")) {
                var m = java.util.regex.Pattern.compile("(?<!\\d)(\\d{4})(?!\\d)").matcher(t);
                if (ciiu == null && m.find()) {
                    ciiu = m.group(1);
                }
            }
        }
        String direccion = null;
        for (JsonNode nodo : nodos(donde, DIRECCION)) {
            for (String t : textos(nodo, "address", "street", "line", "direccion", "value")) {
                if (direccion == null && !t.isBlank()) {
                    direccion = t.strip();
                }
            }
        }
        String razonSocial = null;
        for (JsonNode nodo : nodos(donde, RAZON_SOCIAL)) {
            if (razonSocial == null && nodo.isString() && !nodo.asString().isBlank()) {
                razonSocial = nodo.asString().strip();
            }
        }
        return new Rues(true, razonSocial, matricula(data).orElse(null), ciiu, direccion, representantes, socios, telefonos);
    }

    /**
     * Lo único del RUES que se guarda: datos de la empresa y huellas, con la forma que {@link #rues} vuelve a leer. Los
     * nombres, documentos, teléfonos y cualquier campo que no usamos se quedan por fuera (docs/legal.md).
     */
    public static JsonNode ruesSinPersonas(JsonNode data) {
        Rues r = rues(data);
        ObjectNode limpio = JsonNodeFactory.instance.objectNode().put("found", r.encontrada());
        if (r.encontrada()) {
            ObjectNode entidad = limpio.putObject("entity").put("name", r.razonSocial()).put("ciiu", r.ciiu())
                    .put("address", r.direccion())
                    .put("registration_date", r.matricula() == null ? null : r.matricula().toString());
            ArrayNode representantes = entidad.putArray("legal_representatives");
            r.representantes().forEach(h -> representantes.addObject().put("document_number", h));
            ArrayNode socios = entidad.putArray("partners");
            r.socios().forEach(h -> socios.addObject().put("document_number", h));
            ArrayNode telefonos = entidad.putArray("phones");
            r.telefonos().forEach(telefonos::add);
        }
        return limpio;
    }

    /** El RUES busca por número: una cédula igual al NIT trae a una persona que no es la empresa. */
    private static boolean esPersona(JsonNode data) {
        String clase = data.path("entity").path("identification_class").asString("");
        return !clase.isBlank() && !clase.strip().equalsIgnoreCase("NIT");
    }

    // Nombres posibles de cada campo del RUES. La forma real se vio el 12 de diciembre de 2026: `primary_activity`,
    // `commercial_*`, `fiscal_*` y, fuera de `entity`, `related_parties`. Los demás nombres son supuestos.
    static final List<String> REPRESENTANTES = List.of("legal_representatives", "legal_representative", "representatives",
            "representantes_legales", "representante_legal", "representantes");
    static final List<String> SOCIOS = List.of("partners", "shareholders", "members", "associates", "socios", "accionistas");
    static final List<String> TELEFONOS = List.of("phones", "phone", "telephone", "telephones", "mobile_phone",
            "commercial_phone", "phone_number", "telefono", "telefonos", "telefono_comercial_1", "telefono_comercial_2",
            "telefono_comercial_3", "commercial_phones", "fiscal_phones");
    static final List<String> CIIU = List.of("primary_activity", "ciiu", "ciiu_code", "economic_activity", "main_activity", "economic_activities",
            "activities", "actividad_economica", "cod_ciiu_act_econ_pri");
    static final List<String> DIRECCION = List.of("commercial_address", "fiscal_address", "address", "business_address", "direccion_comercial",
            "direccion");
    static final List<String> RAZON_SOCIAL = List.of("name", "business_name", "company_name", "razon_social");
    private static final List<String> DOCUMENTO = List.of("document_number", "document", "id_number", "identification",
            "identification_number", "numero_identificacion", "documento", "numero_documento", "nit");

    /** Huellas de los documentos de una lista de personas. Sin documento (solo el nombre) no se compara: homónimos. */
    private static Set<String> personas(JsonNode[] donde, List<String> campos) {
        Set<String> huellas = new TreeSet<>();
        for (JsonNode nodo : nodos(donde, campos)) {
            for (JsonNode persona : elementos(nodo)) {
                String documento = null;
                if (persona.isObject()) {
                    for (String campo : DOCUMENTO) {
                        String d = persona.path(campo).asString("");
                        if (documento == null && d.replaceAll("\\D", "").length() >= 5) {
                            documento = d;
                        }
                    }
                } else if (persona.isValueNode() && persona.asString("").replaceAll("\\D", "").length() >= 5
                        && persona.asString("").matches("[\\d.\\-\\s]+")) {
                    documento = persona.asString();
                }
                String huella = Huella.documento(documento);
                if (huella != null) {
                    huellas.add(huella);
                }
            }
        }
        return huellas;
    }

    private static List<JsonNode> nodos(JsonNode[] donde, List<String> campos) {
        List<JsonNode> encontrados = new ArrayList<>();
        for (JsonNode n : donde) {
            for (String campo : campos) {
                JsonNode v = n.path(campo);
                if (!v.isMissingNode() && !v.isNull()) {
                    encontrados.add(v);
                }
            }
        }
        return encontrados;
    }

    /** Un valor suelto, un arreglo de valores o de objetos con alguno de los `campos`. */
    private static List<String> textos(JsonNode nodo, String... campos) {
        List<String> salida = new ArrayList<>();
        for (JsonNode v : elementos(nodo)) {
            if (v.isValueNode()) {
                salida.add(v.asString(""));
            } else if (v.isObject()) {
                for (String campo : campos) {
                    if (v.path(campo).isValueNode()) {
                        salida.add(v.path(campo).asString(""));
                    }
                }
            }
        }
        return salida;
    }

    private static List<JsonNode> elementos(JsonNode nodo) {
        List<JsonNode> lista = new ArrayList<>();
        if (nodo.isArray()) {
            nodo.forEach(lista::add);
        } else {
            lista.add(nodo);
        }
        return lista;
    }

    /** Antecedentes en la Procuraduría: cuántos registros trae. Con `has_records` y sin detalle, cuenta uno. */
    public static int antecedentes(JsonNode data) {
        if (!data.path("found").asBoolean(true) || !data.path("has_records").asBoolean(false)) {
            return 0;
        }
        return Math.max(1, data.path("records").size());
    }

    /** Lo único de la Procuraduría que se guarda: cuántos registros hay, sin su contenido. */
    public static JsonNode antecedentesSinDetalle(JsonNode data) {
        int cuantos = antecedentes(data);
        ObjectNode limpio = JsonNodeFactory.instance.objectNode().put("has_records", cuantos > 0);
        ArrayNode registros = limpio.putArray("records");
        for (int i = 0; i < cuantos; i++) {
            registros.addObject();
        }
        return limpio;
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
