package com.hackcroma.ciudadania.domain;

import java.util.Arrays;
import java.util.List;

/**
 * Las tres rutas que puede tomar quien no recibió la ayuda. Los requisitos y plazos se verificaron el 13 de diciembre de
 * 2026 en las fuentes que se citan (docs/ciudadania.md dice cuáles y qué no se pudo verificar). Es orientación, no
 * asesoría jurídica.
 */
public enum Ruta {

    PETICION("Derecho de petición", "Pedirle a la entidad información o una respuesta.",
            List.of("Es gratis y no necesita abogado.",
                    "Puede ser escrita o verbal. Pida el número de radicado.",
                    "Lleva su nombre, documento y dirección, qué pide y por qué."),
            "La entidad tiene 15 días hábiles para responder. Puede tomarse hasta el doble si le avisa antes. "
                    + "Por el sismo, algunas entidades pueden suspender plazos hasta el 31 de diciembre de 2026.",
            "En la ventanilla, el correo o la página de la entidad. Si no es la competente, debe trasladarla.",
            List.of(Fuente.CONSTITUCION, Fuente.LEY_1755, Fuente.DECRETO_1384)),

    VEEDURIA("Veeduría ciudadana", "Vigilar entre varias personas cómo se entrega y se gasta la ayuda.",
            List.of("Se necesitan varias personas, que eligen a sus veedores y firman un acta.",
                    "No puede ser veedor quien trabaja o contrata con el programa, ni un funcionario público.",
                    "Puede pedir información y correctivos. No puede detener una obra o un programa por su cuenta."),
            "No tiene plazo: dura lo que diga el acta.",
            "Se inscribe en la personería del municipio o en la cámara de comercio.",
            List.of(Fuente.LEY_850)),

    TUTELA("Acción de tutela", "Pedirle a un juez que proteja un derecho fundamental vulnerado o amenazado.",
            List.of("No necesita abogado. Si es urgente, puede ser verbal.",
                    "Sirve cuando no hay otro medio judicial, o para evitar un daño que no se podría reparar.",
                    "Debe jurar que no presentó otra por los mismos hechos.",
                    "No asegura la ayuda: el juez decide si hubo un derecho vulnerado."),
            "El juez decide en máximo 10 días. Si no está de acuerdo, puede impugnar en los 3 días siguientes a la notificación.",
            "Ante los jueces del lugar donde ocurre el problema: municipales si es contra la alcaldía, la gobernación o un "
                    + "particular; del circuito si es contra una entidad nacional.",
            List.of(Fuente.CONSTITUCION, Fuente.DECRETO_2591, Fuente.DECRETO_333));

    /** Días hábiles de la regla general para responder una petición (Ley 1755 de 2015, art. 14). */
    public static final int PLAZO_PETICION = 15;

    public static final String AVISO = "Es orientación general y no reemplaza a un abogado. KUPO no presenta nada por usted.";

    public record Fuente(String nombre, String url) {
        private static final String MINTIC = "https://normograma.mintic.gov.co/mintic/compilacion/docs/";
        static final Fuente CONSTITUCION = new Fuente("Constitución Política, artículos 23 y 86", MINTIC + "constitucion_politica_1991.htm");
        static final Fuente LEY_1755 = new Fuente("Ley 1755 de 2015, artículos 13 a 21", MINTIC + "ley_1755_2015.htm");
        static final Fuente LEY_850 = new Fuente("Ley 850 de 2003, artículos 1 a 3 y 16 a 20", MINTIC + "ley_0850_2003.htm");
        static final Fuente DECRETO_2591 = new Fuente("Decreto 2591 de 1991", MINTIC + "decreto_2591_1991.htm");
        static final Fuente DECRETO_333 = new Fuente("Decreto 333 de 2021, artículo 1", MINTIC + "decreto_0333_2021.htm");
        static final Fuente DECRETO_1384 = new Fuente("Decreto 1384 de 2026, artículo 2",
                "https://cancilleria.gov.co/normograma/compilacion/docs/decreto_1384_2026.htm");
    }

    public record Contacto(String nombre, String telefono, String cuando) {
    }

    /** Con quién hablar. La personería cambia en cada municipio: no se inventa su teléfono. */
    public static final List<Contacto> PERSONAS = List.of(
            new Contacto("Emergencias", "123", "Si hay peligro ahora."),
            new Contacto("Defensoría del Pueblo", "01 8000 914 814", "Orienta gratis y puede presentar la tutela si usted se lo pide."),
            new Contacto("Contraloría General", "01 8000 910 060", "Si cree que se perdió plata pública."),
            new Contacto("Personería de su municipio", null, "Orienta y acompaña en persona."));

    public final String nombre;
    public final String para;
    public final List<String> requisitos;
    public final String plazo;
    public final String donde;
    public final List<Fuente> fuentes;

    Ruta(String nombre, String para, List<String> requisitos, String plazo, String donde, List<Fuente> fuentes) {
        this.nombre = nombre;
        this.para = para;
        this.requisitos = requisitos;
        this.plazo = plazo;
        this.donde = donde;
        this.fuentes = fuentes;
    }

    public String codigo() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public static Ruta de(String codigo) {
        return Arrays.stream(values()).filter(r -> r.codigo().equals(codigo)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("la ruta debe ser peticion, veeduria o tutela"));
    }

    public record Consejo(String ruta, String porque) {
    }

    /**
     * La recomendada. La persona elige otra si quiere. La tutela solo se sugiere con un riesgo urgente o con una petición
     * vencida; si no, primero la petición, que es gratis y deja prueba.
     */
    public static Consejo aconsejar(boolean urgente, boolean vencida, boolean colectivo) {
        if (urgente) {
            return new Consejo(TUTELA.codigo(), "Hay un riesgo urgente para la vida, la salud o lo básico. Si hay peligro ahora, llame primero al 123.");
        }
        if (vencida) {
            return new Consejo(TUTELA.codigo(), "La entidad no respondió a tiempo. La tutela protege el derecho a que le respondan, no a que le digan que sí.");
        }
        if (colectivo) {
            return new Consejo(VEEDURIA.codigo(), "Les pasó a varias familias: entre todas pueden vigilar la entrega y el gasto.");
        }
        return new Consejo(PETICION.codigo(), "Es gratis, obliga a la entidad a responder y deja prueba de que usted reclamó.");
    }
}
