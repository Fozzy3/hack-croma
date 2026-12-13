package com.hackcroma.alertas.application;

import com.hackcroma.alertas.application.ExpedienteService.Expediente;
import com.hackcroma.shared.Movimientos;
import java.util.List;
import java.util.Map;

/**
 * El mismo expediente en Markdown, para imprimir. Se arma desde `contenido`: no hay datos que no estén en el JSON,
 * y el hash que se imprime es el del JSON.
 */
public final class ExpedienteMarkdown {

    private ExpedienteMarkdown() {
    }

    @SuppressWarnings("unchecked")
    public static String de(Expediente x, String urlJson) {
        Map<String, Object> c = x.contenido();
        Map<String, Object> h = (Map<String, Object>) c.get("hechos");
        Map<String, Object> p = (Map<String, Object>) c.get("partes");
        Map<String, Object> e = (Map<String, Object>) c.get("evidencia");
        Map<String, Object> cad = (Map<String, Object>) c.get("cadenaDeCustodia");
        StringBuilder md = new StringBuilder();

        md.append("# Expediente para la Contraloría: alerta #").append(c.get("alertaId")).append("\n\n");
        md.append("- **Formato:** ").append(x.formato()).append("\n");
        md.append("- **Generado:** ").append(x.generadoEn()).append(" (no entra en el hash)\n");
        md.append("- **SHA-256 del contenido:** `").append(x.integridad().get("sha256")).append("`\n\n");
        md.append("> ").append(h.get("advertencia")).append("\n\n");

        md.append("## 1. Hechos\n\n").append(texto(h.get("resumen"))).append("\n\n");
        Map<String, Object> regla = (Map<String, Object>) h.get("regla");
        md.append("| Campo | Valor |\n|---|---|\n");
        fila(md, "Regla", "`" + regla.get("codigo") + "`: " + regla.get("nombre"));
        fila(md, "Mensaje de la regla", regla.get("mensaje"));
        fila(md, "Sobre", h.get("sobre"));
        fila(md, "Estado", h.get("estado"));
        fila(md, "Abierta en", h.get("abiertaEn"));
        ((Map<String, Object>) h.get("montos")).forEach((k, v) -> fila(md, k,
                v instanceof Number n && !k.startsWith("cantidad") ? Movimientos.pesos(n.longValue()) + " (" + n + ")" : v));
        if (h.get("decision") instanceof Map<?, ?> d) {
            fila(md, "Decisión", d.get("resultado") + ", motivo " + d.get("motivo") + ", el " + d.get("resueltaEn"));
            fila(md, "Justificación", d.get("justificacion"));
            fila(md, "En cascada", d.get("enCascada"));
        }
        md.append("\n");

        md.append("## 2. Partes\n\n");
        if (p.get("entidad") instanceof Map<?, ?> ent) {
            md.append("- **Entidad / actor:** ").append(ent.get("nombre")).append(" (").append(ent.get("tipo")).append(", actor #")
                    .append(ent.get("actorId")).append(")\n");
        }
        if (p.get("proveedor") instanceof Map<?, ?> prov) {
            md.append("- **Proveedor:** ").append(prov.get("razonSocial")).append(", NIT ").append(prov.get("nit"))
                    .append(", CIIU ").append(prov.get("ciiu")).append(", estado ").append(prov.get("estado")).append("\n");
        }
        for (Map<String, Object> o : (List<Map<String, Object>>) p.get("otrasEmpresasQueCotizaron")) {
            md.append("- **Otra empresa que cotizó:** ").append(o.get("razonSocial")).append(", NIT ").append(o.get("nit")).append("\n");
        }
        Map<String, Object> ben = (Map<String, Object>) p.get("beneficiarios");
        md.append("- **Beneficiarios:** ").append(ben.get("familiasConsultadas")).append(" familia(s) consultadas en ")
                .append(ben.get("llamadas")).append(" llamada(s); códigos: ").append(lista(ben.get("codigos"))).append("\n");
        md.append("- ").append(p.get("datosPersonales")).append("\n\n");

        md.append("## 3. Evidencia\n\n");
        if (e.get("factura") instanceof Map<?, ?> f) {
            md.append("### Factura\n\n| Campo | Valor |\n|---|---|\n");
            fila(md, "Factura", "#" + f.get("id") + ", número " + f.get("numero") + ", del " + f.get("fecha"));
            fila(md, "CUFE", "`" + f.get("cufe") + "`");
            fila(md, "Total", pesos(f.get("total")) + " (" + f.get("cantidad") + " × " + pesos(f.get("precioUnitario")) + ")");
            fila(md, "Estado", f.get("estado") + (f.get("regla") == null ? "" : ", regla " + f.get("regla")));
            fila(md, "Verificación", "DIAN " + ((Map<?, ?>) f.get("verificacion")).get("dian") + ", SECOP "
                    + ((Map<?, ?>) f.get("verificacion")).get("secop") + ", RADIAN " + vacio(((Map<?, ?>) f.get("verificacion")).get("radian")));
            Map<?, ?> rec = (Map<?, ?>) f.get("recibidos");
            fila(md, "Recibidos", rec.get("registros") + " registro(s), " + rec.get("cantidad") + " unidades");
            md.append("\n");
            List<Map<String, Object>> mismo = (List<Map<String, Object>>) f.get("mismoCufe");
            if (!mismo.isEmpty()) {
                md.append("Otras facturas con el mismo CUFE:\n\n");
                mismo.forEach(m -> md.append("- Factura #").append(m.get("facturaId")).append(", número ").append(m.get("numero"))
                        .append(", ").append(m.get("estado")).append(m.get("regla") == null ? "" : ", regla " + m.get("regla"))
                        .append(", ").append(m.get("creadaEn")).append("\n"));
                md.append("\n");
            }
        }
        if (e.get("contrato") instanceof Map<?, ?> k) {
            md.append("### Contrato (asignación)\n\n| Campo | Valor |\n|---|---|\n");
            fila(md, "Asignación", "#" + k.get("asignacionId") + ", " + k.get("estado") + (k.get("regla") == null ? "" : ", regla " + k.get("regla")));
            fila(md, "Objeto", k.get("cantidad") + " " + k.get("unidad") + " de «" + k.get("item") + "» en " + k.get("municipio"));
            fila(md, "Valor", pesos(k.get("valor")) + " a " + pesos(k.get("precioUnitario")) + " c/u; referencia " + pesos(k.get("precioReferencia")));
            fila(md, "Acto", k.get("acto"));
            fila(md, "Fase de la urgencia", k.get("faseUrgencia") + " (día " + k.get("diaEmergencia") + ")");
            fila(md, "Justificación de la urgencia", k.get("justificacionUrgencia"));
            fila(md, "Pidió el gasto", k.get("rolQuePidio") + ", el " + k.get("creadaEn"));
            md.append("\n");
        }
        for (Map<String, Object> cot : (List<Map<String, Object>>) e.get("cotizaciones")) {
            md.append("### Comparación de cotizaciones #").append(cot.get("comparacionId")).append(" (").append(cot.get("nivel")).append(")\n\n");
            for (Map<String, Object> emp : (List<Map<String, Object>>) cot.get("empresas")) {
                md.append("- ").append(emp.get("razonSocial")).append(", NIT ").append(emp.get("nit")).append("\n");
            }
            md.append("\n| Señal | Empresas | Evidencia |\n|---|---|---|\n");
            for (Map<String, Object> s : (List<Map<String, Object>>) cot.get("senales")) {
                md.append("| ").append(celda(s.get("tipo"))).append(" | ").append(celda(lista(s.get("empresas")))).append(" | ")
                        .append(celda(s.get("evidencia"))).append(" |\n");
            }
            md.append("\nSHA-256 de la evidencia: `").append(cot.get("evidenciaSha256")).append("`, sellada en el bloque #")
                    .append(cot.get("selladaEnBloque")).append(".\n\n");
        }
        List<Map<String, Object>> llamadas = (List<Map<String, Object>>) e.get("llamadas");
        if (!llamadas.isEmpty()) {
            md.append("### Llamadas a beneficiarios: esperado contra reportado\n\n")
                    .append("| Llamada | Familia | Esperado | Reportado | Respuesta | Veredicto |\n|---|---|---|---|---|---|\n");
            for (Map<String, Object> l : llamadas) {
                Map<?, ?> esp = (Map<?, ?>) l.get("esperado");
                Map<?, ?> rep = (Map<?, ?>) l.get("reportado");
                md.append("| #").append(l.get("llamadaId")).append(" | ").append(celda(l.get("familia"))).append(" | ")
                        .append(celda(esp.get("cantidad") + (esp.get("atributo") == null ? "" : ", " + esp.get("atributo") + " " + esp.get("valor"))))
                        .append(" | ").append(celda((rep.get("cantidad") == null ? "—" : rep.get("cantidad")) + (rep.get("valor") == null ? "" : ", " + rep.get("valor"))))
                        .append(" | ").append(celda(l.get("respuesta"))).append(" | ").append(celda(l.get("veredicto"))).append(" |\n");
            }
            md.append("\n");
        }
        if (e.get("reportesCiudadanos") instanceof Map<?, ?> rc) {
            md.append("### Reportes ciudadanos en ").append(rc.get("municipio")).append("\n\n")
                    .append(rc.get("reportes")).append(" reporte(s): ").append(rc.get("porTipo")).append(". ").append(rc.get("nota")).append("\n\n");
        }
        if (e.get("reputacion") instanceof Map<?, ?> rep) {
            md.append("### Reputación del proveedor\n\nPuntaje actual: ").append(rep.get("puntajeActual")).append(" de 100.\n\n");
            for (Map<String, Object> ev : (List<Map<String, Object>>) rep.get("eventos")) {
                md.append("- ").append(ev.get("creadoEn")).append(": ").append(ev.get("origen")).append(" ").append(ev.get("tipo"))
                        .append(", cambio ").append(ev.get("delta")).append(", queda en ").append(ev.get("puntaje")).append(". ").append(ev.get("detalle")).append("\n");
            }
            md.append("\n");
        }
        List<Map<String, Object>> otras = (List<Map<String, Object>>) e.get("otrasAlertasDelCaso");
        if (!otras.isEmpty()) {
            md.append("### Otras alertas del mismo caso\n\n");
            otras.forEach(a -> md.append("- Alerta #").append(a.get("alertaId")).append(" ").append(a.get("tipo")).append(", ")
                    .append(a.get("estado")).append("\n"));
            md.append("\n");
        }

        md.append("## 4. Línea de tiempo\n\n");
        for (Map<String, Object> t : (List<Map<String, Object>>) c.get("lineaDeTiempo")) {
            md.append("- **").append(t.get("fecha")).append("**: ").append(t.get("evento")).append("\n");
        }
        md.append("\n## 5. Cadena de custodia\n\n").append(cad.get("algoritmo")).append(".\n\n")
                .append("| Bloque | Creado | prevHash | hash | Contenido |\n|---|---|---|---|---|\n");
        for (Map<String, Object> b : (List<Map<String, Object>>) cad.get("bloques")) {
            md.append("| #").append(b.get("id")).append(" | ").append(b.get("creadoEn")).append(" | `").append(b.get("prevHash"))
                    .append("` | `").append(b.get("hash")).append("` | ").append(celda(b.get("contenido")))
                    .append(Boolean.TRUE.equals(b.get("contenidoTapado")) ? " *(con datos personales tapados)*" : "").append(" |\n");
        }
        Map<?, ?> v = (Map<?, ?>) cad.get("verificacionCadenaCompleta");
        md.append("\n**Verificación de la cadena completa al exportar:** ").append(Boolean.TRUE.equals(v.get("valida")) ? "íntegra" : "ROTA")
                .append(", ").append(v.get("bloques")).append(" bloques")
                .append(v.get("rotaEnBloque") == null ? "" : ", primer bloque que no cuadra: #" + v.get("rotaEnBloque")).append(". ")
                .append(v.get("alcance")).append("\n\n");
        Object sello = cad.get("selloExterno");
        md.append("**Sello de tiempo externo (RFC 3161):** ")
                .append(sello instanceof String s ? s : "\n\n```\n" + sello + "\n```").append("\n\n");

        md.append("## 6. Normativa\n\n| Norma | Artículo | Tema | Relación con el caso | Estado |\n|---|---|---|---|---|\n");
        for (Map<String, Object> n : (List<Map<String, Object>>) c.get("normativa")) {
            md.append("| ").append(celda(n.get("fuente") == null ? n.get("norma") : "[" + n.get("norma") + "](" + n.get("fuente") + ")"))
                    .append(" | ").append(celda(n.get("articulo") == null ? "—" : n.get("articulo"))).append(" | ").append(celda(n.get("tema")))
                    .append(" | ").append(celda(n.get("relacionConElCaso"))).append(" | ").append(celda(n.get("estado"))).append(" |\n");
        }

        md.append("\n## 7. Cómo verificar este expediente\n\n")
                .append("1. **Hash del expediente.** Descargue el JSON (`").append(urlJson).append("`) y recalcule el SHA-256 del objeto ")
                .append("`contenido` en JSON canónico: claves ordenadas, sin espacios, UTF-8. Debe dar `").append(x.integridad().get("sha256"))
                .append("`.\n\n```sh\npython3 -c 'import json,sys,hashlib; d=json.load(open(sys.argv[1])); ")
                .append("print(hashlib.sha256(json.dumps(d[\"contenido\"],sort_keys=True,separators=(\",\",\":\"),ensure_ascii=False).encode()).hexdigest())' ")
                .append("expediente.json\n```\n\n")
                .append("2. **Cada bloque.** `hash = SHA-256(prevHash + \"|\" + contenido + \"|\" + creadoEn)`. Para los bloques sin datos tapados ")
                .append("se recalcula con lo que trae la tabla de arriba:\n\n```sh\npython3 -c 'import hashlib,sys; ")
                .append("print(hashlib.sha256(f\"{sys.argv[1]}|{sys.argv[2]}|{sys.argv[3]}\".encode()).hexdigest())' PREVHASH 'CONTENIDO' CREADOEN\n```\n\n")
                .append("   Si el bloque dice *con datos personales tapados*, el contenido original (con el correo de quien firmó) está en `GET /ledger` ")
                .append("y se le pide a la entidad: el hash se recalcula con ese texto.\n\n")
                .append("3. **El encadenamiento.** El `prevHash` de cada bloque es el `hash` del anterior en la cadena. `GET /ledger/verify` ")
                .append("recalcula la cadena entera desde el génesis (64 ceros) y compara la huella del estado de los datos.\n\n")
                .append("4. **Las cotizaciones.** El SHA-256 de la evidencia de cada comparación aparece escrito dentro del bloque que la selló.\n");
        return md.toString();
    }

    private static void fila(StringBuilder md, String campo, Object valor) {
        md.append("| ").append(celda(campo)).append(" | ").append(celda(valor == null ? "—" : valor)).append(" |\n");
    }

    private static String celda(Object v) {
        return v == null ? "—" : v.toString().replace("|", "\\|").replace("\n", " ");
    }

    private static String vacio(Object v) {
        return v == null || v.toString().isBlank() ? "sin eventos" : v.toString();
    }

    private static String texto(Object v) {
        return v == null ? "" : v.toString();
    }

    private static String lista(Object v) {
        return v instanceof List<?> l ? (l.isEmpty() ? "ninguno" : String.join(", ", l.stream().map(String::valueOf).toList())) : texto(v);
    }

    private static String pesos(Object v) {
        return v instanceof Number n ? Movimientos.pesos(n.longValue()) : "—";
    }
}
