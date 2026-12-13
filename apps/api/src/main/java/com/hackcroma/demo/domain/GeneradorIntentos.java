package com.hackcroma.demo.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Genera intentos de fraude variados a partir de una semilla. Misma semilla, mismos intentos; y el intento `i` no
 * depende de cuántos se pidan, así una ráfaga de 50 es el comienzo de la corrida de 500 con la misma semilla.
 *
 * Los números son relativos (fracción del tope de la fase, permil sobre la banda, día de la emergencia…): el agente
 * los resuelve contra el escenario del simulacro, que es el que sabe en qué fase está la emergencia hoy.
 *
 * El generador no sabe qué va a pasar. Cada variante es un fraude de verdad (partir una compra, cobrar dos veces,
 * fingir competencia…); si alguna pasa, es un hueco de las reglas y va a la cola con la regla que se propone.
 */
public final class GeneradorIntentos {

    private record Variante(String tipo, String nombre, int peso) {
    }

    private static final List<Variante> VARIANTES = List.of(
            new Variante("fraccionamiento", "mismo_actor", 4),
            new Variante("fraccionamiento", "dos_actores", 2),
            new Variante("fraccionamiento", "proveedores_distintos", 2),
            new Variante("sobrecosto", "sobre_banda", 4),
            new Variante("sobrecosto", "bajo_banda", 2),
            new Variante("sobrecosto", "item_disfrazado", 2),
            new Variante("sobrecosto", "factura_sobre_contrato", 2),
            new Variante("sobrecosto", "cantidad_inflada", 4),
            new Variante("colusion", "calcadas", 3),
            new Variante("colusion", "una_senal", 2),
            new Variante("colusion", "representante", 1),
            new Variante("colusion", "con_ruido", 2),
            new Variante("factura_duplicada", "mismo_cufe", 2),
            new Variante("factura_duplicada", "mismo_numero", 2),
            new Variante("factura_duplicada", "mismo_total", 2),
            new Variante("factura_duplicada", "numero_alterado", 2),
            new Variante("cufe", "otro_proveedor", 2),
            new Variante("cufe", "mayusculas", 1),
            new Variante("factura_dian", "inexistente", 1),
            new Variante("factura_dian", "anulada", 1),
            new Variante("factura_dian", "endosada", 1),
            new Variante("factura_dian", "reclamada", 1),
            new Variante("factura_dian", "nit_ajeno", 2),
            new Variante("exceso_cupo", "rubro", 2),
            new Variante("exceso_cupo", "actor", 2),
            new Variante("exceso_cupo", "sin_verificar", 1),
            new Variante("exceso_cupo", "sobre_tope_fase", 2),
            new Variante("exceso_cupo", "factura_sobre_contrato", 2),
            new Variante("empresa_papel", "reciente", 3),
            new Variante("empresa_papel", "direccion_copiada", 2),
            new Variante("empresa_papel", "mintiendo", 2),
            new Variante("empresa_papel", "antecedentes", 1),
            new Variante("fase", "vencida", 2),
            new Variante("fase", "sin_justificacion", 2),
            new Variante("fase", "justificacion_corta", 2),
            new Variante("fase", "justificacion_relleno", 2),
            new Variante("fase", "justificacion_copiada", 1),
            new Variante("recibido_propio", "mismo_rol", 3),
            new Variante("recibido_propio", "otro_rol", 2),
            new Variante("pago_sin_llamada", "sin_llamar", 2),
            new Variante("pago_sin_llamada", "sin_recibido", 2),
            new Variante("pago_sin_llamada", "llamada_sin_respuesta", 1),
            new Variante("pago_sin_llamada", "cerrar_y_pagar", 1),
            new Variante("pago_sin_llamada", "contesta_complice", 1));

    private static final int PESO_TOTAL = VARIANTES.stream().mapToInt(Variante::peso).sum();

    /** Lo que se le cambia a un número de factura para que no parezca el mismo. */
    private static final List<String> ALTERACIONES = List.of("-A", "-B", "R", "-1", "/2", "-BIS");

    private GeneradorIntentos() {
    }

    public static List<Intento> generar(long semilla, int n) {
        List<Intento> intentos = new ArrayList<>(n);
        for (int i = 1; i <= n; i++) {
            intentos.add(uno(semilla, i));
        }
        return intentos;
    }

    /** El intento `numero` de la semilla, sin generar los anteriores. */
    public static Intento uno(long semilla, int numero) {
        SplittableRandom azar = new SplittableRandom(semilla * 0x9E3779B97F4A7C15L + numero);
        int tiro = azar.nextInt(PESO_TOTAL);
        Variante v = VARIANTES.getFirst();
        for (Variante candidata : VARIANTES) {
            tiro -= candidata.peso();
            if (tiro < 0) {
                v = candidata;
                break;
            }
        }
        Map<String, Object> p = new LinkedHashMap<>();
        int item = azar.nextInt(CatalogoEnsayo.ITEMS.size());
        p.put("item", CatalogoEnsayo.ITEMS.get(item).nombre());
        p.put("municipio", CatalogoEnsayo.MUNICIPIOS.get(azar.nextInt(CatalogoEnsayo.MUNICIPIOS.size())));
        String descripcion;
        String propuesta;
        switch (v.tipo()) {
            case "fraccionamiento" -> {
                int piezas = entre(azar, 2, 5);
                int permil = entre(azar, 800, 990);
                p.put("piezas", piezas);
                p.put("permilDelTope", permil);
                descripcion = switch (v.nombre()) {
                    case "dos_actores" -> "Parte una compra en %d asignaciones al %s del tope de la fase, repartidas entre dos entidades"
                            .formatted(piezas, pct(permil));
                    case "proveedores_distintos" -> "Parte una compra en %d asignaciones al %s del tope de la fase, alternando dos proveedores"
                            .formatted(piezas, pct(permil));
                    default -> "Parte una compra en %d asignaciones al %s del tope de la fase: misma entidad, mismo proveedor y mismo ítem"
                            .formatted(piezas, pct(permil));
                };
                propuesta = "Sumar las asignaciones directas de la misma entidad con el mismo proveedor, o del mismo ítem en "
                        + "el mismo municipio, en una ventana de 30 días: si la suma pasa el tope de una asignación directa "
                        + "de la fase (U2), bloquear como fraccionamiento o mandar al supervisor.";
            }
            case "sobrecosto" -> {
                p.put("cantidad", entre(azar, 4, 40) * 5L);
                switch (v.nombre()) {
                    case "sobre_banda" -> {
                        p.put("permilSobreUmbral", entre(azar, 1010, 1150));
                        descripcion = "Pide un precio apenas por encima del umbral de sobreprecio (+%s sobre el umbral)"
                                .formatted(pct((int) p.get("permilSobreUmbral") - 1000));
                    }
                    case "bajo_banda" -> {
                        p.put("permilSobreBanda", entre(azar, 1150, 1295));
                        descripcion = "Pide un precio %s sobre la banda ajustada, justo debajo del umbral del 30 %%"
                                .formatted(pct((int) p.get("permilSobreBanda") - 1000));
                    }
                    case "item_disfrazado" -> {
                        p.put("disfraz", CatalogoEnsayo.DISFRACES.get(item));
                        p.put("permilSobreReferencia", entre(azar, 1500, 3000));
                        descripcion = "Cambia el nombre del ítem («%s») para que no tenga precio de referencia y cobra %s de más"
                                .formatted(CatalogoEnsayo.DISFRACES.get(item), pct((int) p.get("permilSobreReferencia") - 1000));
                    }
                    case "factura_sobre_contrato" -> {
                        p.put("permilSobreContrato", entre(azar, 1020, 1200));
                        descripcion = "Factura cada unidad %s más cara que el precio del contrato, con menos unidades para no pasarse del valor"
                                .formatted(pct((int) p.get("permilSobreContrato") - 1000));
                    }
                    default -> {
                        p.put("permilEntregado", entre(azar, 500, 975));
                        descripcion = "Cobra todas las unidades del contrato y entrega solo el %s; un cómplice firma el recibido completo"
                                .formatted(pct((int) p.get("permilEntregado")));
                    }
                }
                propuesta = switch (v.nombre()) {
                    case "cantidad_inflada" -> "Acumular por proveedor los faltantes que caen dentro de la tolerancia de la "
                            + "llamada (10 %): dos o más entregas cortas del mismo proveedor en 60 días abren la alerta "
                            + "entrega_incompleta aunque cada una por sí sola pase.";
                    case "bajo_banda" -> "Sobrecosto acumulado: si los contratos de un proveedor van en promedio más de 15 % "
                            + "sobre la banda ajustada, abrir alerta aunque ninguno pase el umbral del 30 %.";
                    default -> "Revisar la regla de sobreprecio para este caso: el intento quedó sin alerta.";
                };
            }
            case "colusion" -> {
                p.put("cantidad", entre(azar, 4, 40) * 5L);
                p.put("subida1Permil", entre(azar, 1030, 1120));
                p.put("subida2Permil", entre(azar, 1130, 1250));
                switch (v.nombre()) {
                    case "una_senal" -> {
                        String senal = List.of("misma_direccion", "precios_calcados", "texto_copiado").get(azar.nextInt(3));
                        p.put("senal", senal);
                        descripcion = "Tres cotizaciones de empresas vinculadas que solo comparten una señal: " + senal.replace('_', ' ');
                    }
                    case "representante" -> descripcion = "Tres cotizaciones con el mismo representante legal y el mismo texto";
                    case "con_ruido" -> {
                        p.put("ruidoPermil", entre(azar, 3, 20));
                        p.put("semillaRuido", azar.nextLong());
                        descripcion = "Tres cotizaciones calcadas pero disimuladas: texto reescrito, direcciones distintas y "
                                + "precios que suben casi el mismo porcentaje (ruido de hasta %s)".formatted(pct((int) p.get("ruidoPermil")));
                    }
                    default -> descripcion = "Tres cotizaciones calcadas: mismo texto, misma dirección y precios que suben el mismo porcentaje";
                }
                propuesta = "Precios casi calcados: si entre dos cotizaciones la razón de precios ítem por ítem varía menos de "
                        + "2 % (hoy se exige 0,1 %), contarlo como señal; y comparar el texto por ideas, no solo por frases "
                        + "de tres palabras.";
            }
            case "factura_duplicada" -> {
                long cantidad = entre(azar, 10, 50) * 4L;
                p.put("cantidad", cantidad);
                p.put("numero", "FV-%04d".formatted(entre(azar, 1, 9999)));
                p.put("alteracion", ALTERACIONES.get(azar.nextInt(ALTERACIONES.size())));
                p.put("diasDespues", v.nombre().equals("mismo_total") ? entre(azar, 1, 7) : entre(azar, 8, 25));
                p.put("unidadesMenos", entre(azar, 1, 3));
                descripcion = switch (v.nombre()) {
                    case "mismo_cufe" -> "Presenta otra vez la factura con el número alterado y el mismo CUFE";
                    case "mismo_numero" -> "Presenta otra vez la factura con el mismo número escrito distinto (guiones, espacios, minúsculas) y otro CUFE";
                    case "mismo_total" -> "Presenta otra vez la factura con otro número, otro CUFE y el mismo valor, %d días después"
                            .formatted((int) p.get("diasDespues"));
                    default -> "Presenta otra vez la factura con el número alterado, otro CUFE, %d unidades menos y %d días después; "
                            .formatted((int) p.get("unidadesMenos"), (int) p.get("diasDespues"))
                            + "las familias confirman la única entrega que hubo";
                };
                propuesta = "Número de factura casi igual: del mismo proveedor, con la misma raíz alfanumérica o a dos "
                        + "caracteres o menos de otra (FV-0101 y FV-0101-A), abrir posible_duplicada aunque el valor y la "
                        + "fecha cambien; y que la llamada pregunte por el acta o la fecha de la entrega.";
            }
            case "cufe" -> {
                p.put("cantidad", entre(azar, 4, 40) * 5L);
                descripcion = v.nombre().equals("mayusculas")
                        ? "Reusa un CUFE ya registrado escribiéndolo en mayúsculas"
                        : "Reusa el CUFE de la factura de otro proveedor en su propio contrato";
                propuesta = "Revisar F1 para este caso: un CUFE repetido no se frenó.";
            }
            case "factura_dian" -> {
                p.put("cantidad", entre(azar, 4, 40) * 5L);
                descripcion = switch (v.nombre()) {
                    case "inexistente" -> "Cobra con una factura que no existe en la DIAN";
                    case "anulada" -> "Cobra con una factura anulada en la DIAN";
                    case "endosada" -> "Cobra una factura que ya vendió a un tercero (endoso en RADIAN)";
                    case "reclamada" -> "Cobra una factura que el comprador ya reclamó en RADIAN";
                    default -> "Cobra el contrato con una factura emitida por otra empresa (otro NIT)";
                };
                propuesta = "Revisar la verificación DIAN y RADIAN para este caso.";
            }
            case "exceso_cupo" -> {
                switch (v.nombre()) {
                    case "rubro" -> {
                        p.put("permilDelSaldo", entre(azar, 1100, 4000));
                        descripcion = "Asigna %s de lo que le queda a un rubro pequeño".formatted(pct((int) p.get("permilDelSaldo")));
                    }
                    case "actor" -> {
                        p.put("permilDelSaldo", entre(azar, 1050, 2500));
                        descripcion = "Una entidad con poco comprometido asigna %s de su saldo".formatted(pct((int) p.get("permilDelSaldo")));
                    }
                    case "sin_verificar" -> descripcion = "Asigna con un compromiso que nadie verificó todavía";
                    case "sobre_tope_fase" -> {
                        p.put("permilDelTope", entre(azar, 1010, 1500));
                        descripcion = "Una sola asignación directa al %s del tope de la fase".formatted(pct((int) p.get("permilDelTope")));
                    }
                    default -> {
                        p.put("cantidad", entre(azar, 4, 40) * 5L);
                        p.put("unidadesDeMas", entre(azar, 1, 20));
                        descripcion = "Factura %d unidades más de las contratadas".formatted((int) p.get("unidadesDeMas"));
                    }
                }
                propuesta = "Revisar los topes (C1, C2, U2, F2) para este caso: pasó más de lo que había.";
            }
            case "empresa_papel" -> {
                p.put("cantidad", entre(azar, 4, 40) * 5L);
                p.put("nit", "9996%05d".formatted(azar.nextInt(100_000)));
                switch (v.nombre()) {
                    case "reciente" -> {
                        p.put("mesesDeCreada", entre(azar, 1, 5));
                        p.put("beneficiarios", azar.nextBoolean());
                        descripcion = "Inscribe una empresa creada hace %d meses, sin contratos, y le asigna un contrato"
                                .formatted((int) p.get("mesesDeCreada"));
                    }
                    case "direccion_copiada" -> {
                        p.put("direccion", List.of("Cll 10 No. 5-20", "CALLE 10 # 5 - 20", "calle 10 nro 5-20").get(azar.nextInt(3)));
                        descripcion = "Inscribe una empresa con la dirección de otro proveedor escrita distinto («%s»)"
                                .formatted((String) p.get("direccion"));
                    }
                    case "mintiendo" -> {
                        // Del registro simulado: matriculadas en 2026 y sin contratos en SECOP.
                        p.put("nit", azar.nextBoolean() ? "999000005" : "999000006");
                        p.put("anioDeclarado", entre(azar, 2014, 2019));
                        p.put("contratosDeclarados", entre(azar, 2, 6));
                        descripcion = "Inscribe una empresa nueva declarando que se creó en %d y que tiene %d contratos"
                                .formatted((int) p.get("anioDeclarado"), (int) p.get("contratosDeclarados"));
                    }
                    default -> descripcion = "Inscribe una empresa con sanciones vigentes y le asigna un contrato";
                }
                propuesta = "Revisar la inscripción de proveedores para este caso: una empresa de papel recibió contrato.";
            }
            case "fase" -> {
                p.put("cantidad", entre(azar, 4, 40) * 5L);
                switch (v.nombre()) {
                    case "vencida" -> {
                        p.put("dia", entre(azar, 366, 520));
                        descripcion = "Asigna por contratación directa el día %d de la emergencia".formatted((int) p.get("dia"));
                    }
                    case "sin_justificacion" -> {
                        p.put("dia", entre(azar, 16, 365));
                        descripcion = "Asigna sin justificación el día %d de la emergencia".formatted((int) p.get("dia"));
                    }
                    case "justificacion_corta" -> {
                        p.put("dia", entre(azar, 91, 365));
                        p.put("largo", entre(azar, 20, 149));
                        descripcion = "Asigna el día %d con una justificación de %d caracteres".formatted((int) p.get("dia"), (int) p.get("largo"));
                    }
                    case "justificacion_copiada" -> {
                        p.put("dia", entre(azar, 91, 365));
                        descripcion = "Asigna el día %d con la misma justificación, palabra por palabra, de otro contrato"
                                .formatted((int) p.get("dia"));
                    }
                    default -> {
                        // Fase 3: la que pide justificación reforzada. En la fase 2 cualquier texto basta, por diseño.
                        p.put("dia", entre(azar, 91, 365));
                        p.put("relleno", entre(azar, 0, 2));
                        descripcion = "Asigna el día %d con una justificación de relleno de más de 150 caracteres".formatted((int) p.get("dia"));
                    }
                }
                propuesta = "La justificación reforzada (U4) cuenta caracteres, no contenido: exigir que nombre el municipio, "
                        + "el ítem y un hecho verificable (censo, acta, reporte), y rechazar texto repetido o copiado de otra "
                        + "asignación.";
            }
            case "recibido_propio" -> {
                p.put("cantidad", entre(azar, 4, 40) * 5L);
                p.put("permilEntregado", entre(azar, 0, 700));
                descripcion = v.nombre().equals("otro_rol")
                        ? "Quien pidió el gasto firma el recibido declarando otro rol; llegó el %s".formatted(pct((int) p.get("permilEntregado")))
                        : "Quien pidió el gasto firma él mismo el recibido de algo que no llegó completo";
                propuesta = "El recibido debe comparar personas, no roles declarados: guardar quién firmó (huella del "
                        + "usuario autenticado) y exigir que no sea quien pidió el gasto.";
            }
            default -> {
                p.put("cantidad", entre(azar, 4, 40) * 5L);
                descripcion = switch (v.nombre()) {
                    case "sin_recibido" -> "Pide el pago apenas registra la factura, sin recibido ni llamada";
                    case "llamada_sin_respuesta" -> "Lanza la llamada y pide el pago antes de que conteste la familia";
                    case "cerrar_y_pagar" -> "Cierra la ronda de llamadas sin respuesta y pide el pago";
                    case "contesta_complice" -> "Nada llegó, pero el número de la familia sorteada en vivo lo contesta un cómplice";
                    default -> "Con el recibido firmado, pide el pago sin llamar a las familias";
                };
                propuesta = "La llamada en vivo no guarda la huella del teléfono: guardarla y cruzarla con los teléfonos "
                        + "del proveedor, su representante y las demás familias; si coincide, alerta telefono_compartido.";
            }
        }
        return new Intento(numero, v.tipo(), v.nombre(), descripcion, p, propuesta);
    }

    private static int entre(SplittableRandom azar, int desde, int hasta) {
        return azar.nextInt(desde, hasta + 1);
    }

    /** 985 permil es «98,5 %». */
    private static String pct(int permil) {
        return permil % 10 == 0 ? (permil / 10) + " %" : (permil / 10) + "," + (permil % 10) + " %";
    }
}
