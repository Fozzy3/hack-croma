package com.hackcroma.llamadas.domain;

import com.hackcroma.shared.Movimientos;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Denuncia asistida: cuando la familia dice que no le llegó la ayuda (o le llegó menos), se le orienta sobre a qué
 * entidad acudir y se le arma un borrador con los datos del caso. El borrador se genera, nunca se envía solo.
 *
 * Sin datos personales de la familia: ni nombre, ni teléfono, ni el código de familia de la lista de la entidad.
 * Lo que la identifique lo escribe ella misma, si quiere, sobre el borrador.
 *
 * Los canales son los nombres oficiales y los sitios raíz de cada entidad, sin rutas internas que puedan cambiar.
 * De la Personería no se inventa dirección: se dice «la Personería de <municipio>».
 */
public final class Denuncia {

    public static final List<String> VEREDICTOS = List.of("no_recibio", "entrega_incompleta");

    private Denuncia() {
    }

    /** Lo que se sabe del caso, todo de la plataforma. `cantidadReportada` es lo que dijo la familia. */
    public record Hechos(long llamadaId, String veredicto, String municipio, String rubro, String item, String unidad,
                         String actor, String proveedor, long asignacionId, String acto, long facturaId,
                         String facturaNumero, String cufe, LocalDate fechaFactura, long cantidadFacturada,
                         long totalFacturado, String estadoFactura, Long cantidadEsperada, Long cantidadReportada,
                         LocalDate fechaVerificacion, Long bloqueId, String huellaBloque, Long alertaId) {

        public long faltan() {
            if (cantidadEsperada == null) {
                return 0;
            }
            return Math.max(0, cantidadEsperada - (cantidadReportada == null ? 0 : cantidadReportada));
        }
    }

    /** `url` null cuando no hay un sitio que se pueda verificar (la Personería de cada municipio). */
    public record Entidad(String codigo, String nombre, String cuando, String canal, String url, boolean recomendada) {
    }

    /** `aplica` false: el veredicto no es no_recibio ni entrega_incompleta, y no hay borrador. */
    public record Borrador(long llamadaId, boolean aplica, String veredicto, String motivo, List<Entidad> entidades,
                           Hechos hechos, String markdown, String aviso) {
    }

    public static final String AVISO = "Este borrador no se envía solo: revíselo, complételo si quiere y preséntelo usted "
            + "mismo ante la entidad que elija. No incluye sus datos personales.";

    public static Borrador noAplica(long llamadaId, String veredicto) {
        return new Borrador(llamadaId, false, veredicto, "La denuncia asistida se ofrece cuando la familia dice que no "
                + "recibió la ayuda o que recibió menos de lo facturado.", List.of(), null, null, AVISO);
    }

    public static Borrador armar(Hechos h) {
        List<Entidad> entidades = entidades(h);
        return new Borrador(h.llamadaId(), true, h.veredicto(), null, entidades, h, markdown(h, entidades), AVISO);
    }

    /** A quién acudir. La Personería va primero: recibe la queja ciudadana y orienta a las demás. */
    public static List<Entidad> entidades(Hechos h) {
        boolean pagada = "pagada".equals(h.estadoFactura());
        String municipio = soloMunicipio(h.municipio());
        List<Entidad> lista = new ArrayList<>();
        lista.add(new Entidad("personeria", "Personería de " + municipio,
                "Primero aquí: recibe quejas ciudadanas, orienta y acompaña la veeduría de la ayuda en el municipio.",
                "Presencial en la Personería de " + municipio + " o por sus canales oficiales.", null, true));
        lista.add(new Entidad("contraloria", "Contraloría General de la República",
                "Si se pagó (o se va a pagar) por ayuda que no llegó: posible daño a los recursos públicos (control fiscal).",
                "Denuncia ciudadana en su sitio oficial.", "https://www.contraloria.gov.co", pagada));
        lista.add(new Entidad("procuraduria", "Procuraduría General de la Nación",
                "Si un servidor público certificó, recibió o pagó lo que no se entregó (conducta disciplinaria).",
                "Queja en su sitio oficial.", "https://www.procuraduria.gov.co", false));
        lista.add(new Entidad("fiscalia", "Fiscalía General de la Nación",
                "Si cree que hubo un delito: cobrar ayuda que no llegó, documentos falsos o apropiarse de lo donado.",
                "Denuncia en su sitio oficial.", "https://www.fiscalia.gov.co", false));
        return lista;
    }

    /** El borrador en Markdown. Los corchetes son para que la persona los llene o los borre. */
    public static String markdown(Hechos h, List<Entidad> entidades) {
        boolean nada = "no_recibio".equals(h.veredicto());
        String unidad = h.unidad() == null || h.unidad().isBlank() ? "unidades" : h.unidad();
        String municipio = h.municipio();
        StringBuilder md = new StringBuilder();
        md.append("# Denuncia ciudadana: ayuda humanitaria ").append(nada ? "no entregada" : "entregada incompleta").append("\n\n");
        md.append("> Borrador generado por la plataforma de seguimiento del gasto de la emergencia. **No se ha enviado a ")
                .append("ninguna entidad.** Revíselo, complételo y preséntelo usted mismo.\n\n");
        md.append("**Para:** ").append(entidades.getFirst().nombre())
                .append(" (o la entidad que elija: Contraloría General de la República, Procuraduría General de la Nación ")
                .append("o Fiscalía General de la Nación).\n\n");
        md.append("**Fecha:** [día en que la presenta]\n\n");

        md.append("## Quién presenta\n\n");
        md.append("[Escriba su nombre y un medio de contacto solo si quiere que le respondan. Puede presentarla sin ")
                .append("identificarse. La plataforma no llena estos datos.]\n\n");

        md.append("## Hechos\n\n");
        md.append("1. Para atender la emergencia en ").append(municipio).append(", ").append(h.actor())
                .append(" contrató «").append(h.item()).append("» (rubro ").append(h.rubro()).append(") con ")
                .append(h.proveedor()).append(", en la asignación #").append(h.asignacionId())
                .append(", justificada en «").append(h.acto()).append("».\n");
        md.append("2. La factura ").append(h.facturaNumero());
        if (h.fechaFactura() != null) {
            md.append(" del ").append(h.fechaFactura());
        }
        md.append(" cobra ").append(h.cantidadFacturada()).append(' ').append(unidad).append(" por ")
                .append(Movimientos.pesos(h.totalFacturado())).append(". Su estado en la plataforma es «")
                .append(h.estadoFactura()).append("».\n");
        md.append("3. En la verificación telefónica");
        if (h.fechaVerificacion() != null) {
            md.append(" del ").append(h.fechaVerificacion());
        }
        md.append(", una familia beneficiaria ");
        if (nada) {
            md.append("informó que **no recibió** «").append(h.item()).append("»");
        } else {
            md.append("informó que recibió **").append(h.cantidadReportada()).append("** ").append(unidad);
        }
        if (h.cantidadEsperada() != null) {
            md.append("; según la factura le correspondían **").append(h.cantidadEsperada()).append("** ").append(unidad)
                    .append(". Faltan ").append(h.faltan()).append(' ').append(unidad);
        }
        md.append(".\n");
        md.append("4. [Agregue lo que sepa: si sus vecinos tampoco recibieron, quién hizo la entrega, fotos o documentos.]\n\n");

        md.append("## Lo que pido\n\n");
        md.append("- Que se verifique si la ayuda facturada se entregó completa a las familias de ").append(municipio).append(".\n");
        md.append("- Que, si no se entregó, no se pague o se recupere lo pagado, y se traslade a la entidad competente.\n");
        md.append("- Que se me informe el número de radicado de esta solicitud.\n\n");

        md.append("## Datos para verificar\n\n");
        md.append("| Dato | Valor |\n|---|---|\n");
        md.append("| Municipio | ").append(celda(municipio)).append(" |\n");
        md.append("| Entidad que contrató | ").append(celda(h.actor())).append(" |\n");
        md.append("| Proveedor | ").append(celda(h.proveedor())).append(" |\n");
        md.append("| Ítem | ").append(celda(h.item())).append(" |\n");
        md.append("| Asignación (contrato) | #").append(h.asignacionId()).append(" |\n");
        md.append("| Factura | ").append(celda(h.facturaNumero())).append(" (#").append(h.facturaId()).append(") |\n");
        md.append("| CUFE de la factura | `").append(celda(h.cufe())).append("` |\n");
        md.append("| Cantidad facturada | ").append(h.cantidadFacturada()).append(' ').append(celda(unidad)).append(" |\n");
        if (h.cantidadEsperada() != null) {
            md.append("| Le correspondía a la familia | ").append(h.cantidadEsperada()).append(' ').append(celda(unidad)).append(" |\n");
        }
        md.append("| Reportado por la familia | ").append(h.cantidadReportada() == null ? "—" : h.cantidadReportada())
                .append(' ').append(celda(unidad)).append(" |\n");
        md.append("| Verificación telefónica | llamada #").append(h.llamadaId()).append(" |\n");
        if (h.alertaId() != null) {
            md.append("| Alerta abierta en la plataforma | #").append(h.alertaId()).append(" |\n");
        }
        if (h.huellaBloque() != null) {
            md.append("| Bloque de la cadena | #").append(h.bloqueId()).append(" |\n");
            md.append("| Huella del bloque (SHA-256) | `").append(h.huellaBloque()).append("` |\n");
        }
        md.append('\n');
        if (h.huellaBloque() != null) {
            md.append("La respuesta de la familia quedó sellada en la cadena de la plataforma. Con la huella del bloque ")
                    .append("cualquiera puede comprobar que el registro no se cambió (verificación pública de la cadena).\n\n");
        }

        md.append("## A dónde llevarla\n\n");
        for (Entidad e : entidades) {
            md.append("- **").append(e.nombre()).append("**: ").append(e.cuando()).append(' ').append(e.canal());
            if (e.url() != null) {
                md.append(' ').append(e.url());
            }
            md.append('\n');
        }
        md.append("\n[Firma, o «Anónimo»]\n");
        return md.toString();
    }

    /** Tal como lo escribió quien contrató; sin municipio, «su municipio». */
    private static String soloMunicipio(String municipio) {
        return municipio == null || municipio.isBlank() ? "su municipio" : municipio.strip();
    }

    /** Una barra en un texto escrito por alguien rompe la tabla de Markdown. */
    private static String celda(String texto) {
        return texto == null ? "—" : texto.replace("|", "/").replace("\n", " ");
    }
}
