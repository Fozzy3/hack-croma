package com.hackcroma.ciudadania.domain;

import java.util.List;

/**
 * El borrador, en texto: una línea con `# ` es el título, con `## ` un subtítulo y con `- ` un punto. Es lo mismo que se
 * lee en la pantalla, se descarga en PDF y se sella. El nombre, el documento y la firma van en blanco: los escribe la
 * persona a mano y KUPO no los conoce.
 */
public final class Documento {

    private static final String RAYA = "______________________________";

    private Documento() {
    }

    /** `ayuda` es null si la persona no ató el caso a una entrega. */
    public record Datos(Ruta ruta, String numero, String entidad, String municipio, String ayuda, String hechos, String pide,
                        boolean urgente) {
    }

    public static String redactar(Datos d) {
        String ayuda = d.ayuda() == null ? "" : "\nAyuda: " + d.ayuda() + ".";
        List<String> partes = switch (d.ruta()) {
            case PETICION -> List.of("# Derecho de petición",
                    "Señores: " + d.entidad() + "\nMunicipio: " + d.municipio() + "\nFecha: " + RAYA,
                    "Con base en el artículo 23 de la Constitución Política y la Ley 1755 de 2015, presento esta petición.",
                    "## Hechos", d.hechos() + ayuda,
                    "## Lo que pido", "- " + d.pide(),
                    "- Que me entreguen el número de radicado y respondan en el plazo del artículo 14 de la Ley 1755 de 2015.",
                    "- Si esta entidad no es la competente, que traslade la petición y me informe (artículo 21).",
                    "## Anexos", "- " + RAYA,
                    "## Quién la presenta", "Nombre: " + RAYA + "\nDocumento: " + RAYA + "\nDirección o correo para responder: " + RAYA
                            + "\nFirma: " + RAYA);
            case VEEDURIA -> List.of("# Acta de constitución de veeduría ciudadana",
                    "Lugar: " + d.municipio() + "\nFecha: " + RAYA,
                    "Nos reunimos y elegimos de forma democrática a los veedores que firman, con base en la Ley 850 de 2003.",
                    "## Objeto de la vigilancia", "Vigilar la entrega y el gasto de la ayuda a cargo de " + d.entidad() + "." + ayuda,
                    "## Por qué", d.hechos(),
                    "## Lo primero que vamos a pedir", "- " + d.pide(),
                    "## Nivel territorial y duración", "Nivel: municipal, " + d.municipio() + "\nDuración: " + RAYA,
                    "## Veedores elegidos", veedor(1), veedor(2), veedor(3),
                    "Declaramos que no tenemos los impedimentos del artículo 19 de la Ley 850 de 2003.",
                    "Esta acta se inscribe en la personería del municipio o en la cámara de comercio.");
            case TUTELA -> List.of("# Acción de tutela",
                    "Señor juez (reparto)\nMunicipio: " + d.municipio() + "\nFecha: " + RAYA,
                    "Presento acción de tutela contra " + d.entidad() + ", con base en el artículo 86 de la Constitución "
                            + "Política y el Decreto 2591 de 1991.",
                    "## Hechos", d.hechos() + ayuda,
                    "## Derecho vulnerado o amenazado",
                    "Escriba cuál cree que es (por ejemplo: petición, vida, salud, mínimo vital o vivienda digna). "
                            + "No hace falta citar la norma.\n" + RAYA,
                    "## Por qué es urgente", d.urgente()
                            ? "Hay un riesgo para la vida, la salud o lo básico para vivir. Explíquelo aquí: " + RAYA
                            : "Si hay un riesgo que no puede esperar, explíquelo aquí: " + RAYA,
                    "## Lo que pido", "- " + d.pide(),
                    "## Juramento", "Declaro bajo la gravedad del juramento que no he presentado otra tutela por los mismos hechos y derechos.",
                    "## Anexos", "- " + RAYA,
                    "## Quién la presenta", "Nombre: " + RAYA + "\nDocumento: " + RAYA + "\nLugar de residencia: " + RAYA
                            + "\nFirma: " + RAYA);
        };
        return String.join("\n", partes) + "\nCaso en KUPO: " + d.numero() + ". " + Ruta.AVISO + "\n";
    }

    private static String veedor(int n) {
        return n + ". Nombre: " + RAYA + "\nDocumento: " + RAYA + "\nResidencia: " + RAYA + "\nFirma: " + RAYA;
    }
}
