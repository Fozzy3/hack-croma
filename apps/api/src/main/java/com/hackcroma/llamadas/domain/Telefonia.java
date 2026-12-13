package com.hackcroma.llamadas.domain;

import java.util.Map;
import java.util.Optional;

/** Llamada telefónica real hecha por un proveedor de voz. La respuesta la trae el proveedor, no el navegador. */
public interface Telefonia {

    /** False si está apagada o le falta configuración: la demo sigue con la llamada en el navegador. */
    boolean activa();

    /** `numero` en formato E.164 (+573001234567). Las variables llenan el guion del agente. */
    Inicio llamar(String numero, Map<String, String> variables);

    Resultado consultar(String conversacion);

    /** El aviso del proveedor al terminar, ya con la firma verificada. Vacío si la firma no cuadra. */
    Optional<Aviso> aviso(String cuerpo, String firma);

    record Inicio(String conversacion, String llamadaSid) {
    }

    /**
     * `estado`: en_curso, terminada o fallida. `respuesta`: si, no, incompleto, no_sabe o sin_confirmar.
     * `origen`: analisis (lo recogió el agente) o transcripcion (lo dedujimos del texto).
     * `cantidad` y `atributo`: lo que la persona dijo que llegó (datos `cantidad` y `atributo` del agente);
     * null si no lo dijo. Se comparan con la factura en {@code LlamadaService}, no aquí.
     */
    record Resultado(String estado, String respuesta, String origen, String transcripcion, Long inicioUnix,
                     Integer duracionSeg, Long cantidad, String atributo) {

        public Resultado(String estado, String respuesta, String origen, String transcripcion, Long inicioUnix,
                         Integer duracionSeg) {
            this(estado, respuesta, origen, transcripcion, inicioUnix, duracionSeg, null, null);
        }

        public static Resultado enCurso() {
            return new Resultado("en_curso", null, null, null, null, null);
        }
    }

    record Aviso(String conversacion, Resultado resultado) {
    }
}
