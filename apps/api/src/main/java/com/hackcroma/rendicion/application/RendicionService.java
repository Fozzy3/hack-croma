package com.hackcroma.rendicion.application;

import com.hackcroma.ai.domain.ChatMessage;
import com.hackcroma.ai.domain.ChatModel;
import com.hackcroma.ai.infrastructure.deepinfra.DeepInfraProperties;
import com.hackcroma.analisis.application.AnalisisService;
import com.hackcroma.beneficiarios.domain.Cobertura;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.rendicion.domain.Guion;
import com.hackcroma.rendicion.domain.VerificadorTexto;
import com.hackcroma.rendicion.domain.VerificadorTexto.Cifra;
import com.hackcroma.rendicion.domain.VerificadorTexto.Rechazo;
import com.hackcroma.rendicion.domain.Voz;
import com.hackcroma.shared.Huella;
import com.hackcroma.shared.Movimientos;
import com.hackcroma.veeduria.domain.TipoReporte;
import com.hackcroma.veeduria.domain.Ubicacion;
import com.hackcroma.veeduria.infrastructure.persistence.Municipios;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/**
 * Rendición de cuentas en audio por municipio, sin cifras inventadas (docs/rendicion.md).
 *
 * <ol>
 *   <li>Hechos: solo agregados del municipio (conteos y sumas), sin nombres de personas ni de proveedores.</li>
 *   <li>Guion: lo escribe el modelo con los hechos; sin key de DeepInfra o si falla, la plantilla.</li>
 *   <li>{@link VerificadorTexto}: la frase con una cifra que no está en los hechos se descarta; con más de
 *       {@code rendicion.maximo-rechazos} descartadas, se usa la plantilla.</li>
 *   <li>Huella: SHA-256 de {@code guion + "\n" + hechos_json}, sellada en la cadena una sola vez.</li>
 *   <li>Voz: MP3 de ElevenLabs si está configurado; si no, la web lee el texto con la voz del navegador.</li>
 * </ol>
 */
@Service
public class RendicionService {

    private static final Logger log = LoggerFactory.getLogger(RendicionService.class);
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale.of("es", "CO"));
    private static final int MAXIMO_ENTRADA = 120;
    private static final int GUARDADAS = 64;
    private static final int AUDIOS = 32;

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final ObjectProvider<Municipios> municipios;
    private final ObjectProvider<AnalisisService> analisis;
    private final ObjectProvider<ChatModel> modelo;
    private final ObjectProvider<DeepInfraProperties> deepInfra;
    private final ObjectProvider<LedgerService> ledger;
    private final ObjectProvider<Movimientos> movimientos;
    private final Voz voz;
    private final int maximoRechazos;

    /** Por huella de los hechos: si no cambiaron, no se vuelve a llamar al modelo ni a sellar. */
    private final Map<String, Rendicion> guardadas = lru(GUARDADAS);
    private final Map<String, byte[]> audios = lru(AUDIOS);

    public RendicionService(JdbcTemplate jdbc, ObjectMapper json, ObjectProvider<Municipios> municipios,
                            ObjectProvider<AnalisisService> analisis, ObjectProvider<ChatModel> modelo,
                            ObjectProvider<DeepInfraProperties> deepInfra, ObjectProvider<LedgerService> ledger,
                            ObjectProvider<Movimientos> movimientos, Voz voz,
                            @Value("${rendicion.maximo-rechazos:2}") int maximoRechazos) {
        this.jdbc = jdbc;
        this.json = json;
        this.municipios = municipios;
        this.analisis = analisis;
        this.modelo = modelo;
        this.deepInfra = deepInfra;
        this.ledger = ledger;
        this.movimientos = movimientos;
        this.voz = voz;
        this.maximoRechazos = Math.max(0, maximoRechazos);
    }

    // ─── respuesta ───

    /** Cómo quedó la verificación. `rechazadas` son las frases del borrador del modelo que no pasaron. */
    public record Verificacion(boolean aprobada, String fuente, boolean plantillaPorRechazos, int maximoRechazos,
                               List<Cifra> cifras, List<Rechazo> rechazadas) {
    }

    /**
     * `texto` = `guion` + `pie` (lo que se lee en voz alta). La huella se recalcula con
     * {@code sha256(guion + "\n" + hechosJson)}.
     */
    public record Rendicion(String municipio, String departamento, String divipola, String guion, String pie, String texto,
                            Map<String, Object> hechos, String hechosJson, Verificacion verificacion, String huella,
                            boolean sellado, String audio, String voz) {
    }

    public Rendicion rendir(String entrada) {
        Lugar lugar = resolver(entrada);
        Map<String, Object> hechos = hechos(lugar);
        String hechosJson = json.writeValueAsString(hechos);
        String clave = Huella.sha256(hechosJson);
        synchronized (guardadas) {
            Rendicion previa = guardadas.get(clave);
            if (previa != null) {
                return previa;
            }
        }
        Rendicion nueva = generar(lugar, hechos, hechosJson);
        synchronized (guardadas) {
            guardadas.put(clave, nueva);
        }
        return nueva;
    }

    public Optional<byte[]> audio(String huella) {
        synchronized (audios) {
            return Optional.ofNullable(audios.get(huella));
        }
    }

    /** Vacía lo guardado: el próximo pedido vuelve a escribir el guion. Para pruebas o tras cambiar la configuración. */
    public void olvidar() {
        synchronized (guardadas) {
            guardadas.clear();
        }
        synchronized (audios) {
            audios.clear();
        }
    }

    private Rendicion generar(Lugar lugar, Map<String, Object> hechos, String hechosJson) {
        String fuente = "plantilla";
        List<Rechazo> rechazadas = List.of();
        boolean porRechazos = false;
        String guion = null;

        Optional<String> borrador = borrador(hechosJson);
        if (borrador.isPresent()) {
            VerificadorTexto.Resultado r = VerificadorTexto.verificar(Guion.acotar(borrador.get()), hechos);
            rechazadas = r.rechazadas();
            if (r.aceptadas().isEmpty() || r.rechazadas().size() > maximoRechazos) {
                porRechazos = true;
            } else {
                guion = r.texto();
                fuente = "deepinfra";
            }
        }
        if (guion == null) {
            guion = Guion.plantilla(hechos);
        }
        // La plantilla pasa por construcción; se verifica igual: lo que no pase, no se dice.
        VerificadorTexto.Resultado fin = VerificadorTexto.verificar(guion, hechos);
        if (!fin.limpio()) {
            log.warn("rendicion plantilla con cifras fuera de los hechos: {}", fin.rechazadas().size());
            guion = fin.texto();
            fin = VerificadorTexto.verificar(guion, hechos);
        }

        String huella = Huella.sha256(guion + "\n" + hechosJson);
        boolean sellado = sellar(lugar, huella);
        String pie = "Huella de verificación " + huella.substring(0, 8) + ".";
        String texto = guion + " " + pie;
        String audio = null;
        Optional<byte[]> mp3 = voz.sintetizar(texto);
        if (mp3.isPresent()) {
            synchronized (audios) {
                audios.put(huella, mp3.get());
            }
            audio = "/rendicion/audio/" + huella;
        }
        log.info("rendicion fuente={} rechazadas={} plantilla_por_rechazos={} sellado={} audio={}", fuente, rechazadas.size(),
                porRechazos, sellado, audio != null);
        return new Rendicion(lugar.municipio, lugar.departamento, lugar.divipola, guion, pie, texto, hechos, hechosJson,
                new Verificacion(fin.limpio(), fuente, porRechazos, maximoRechazos,
                        fin.cifras(), rechazadas),
                huella, sellado, audio, audio != null ? "elevenlabs" : "navegador");
    }

    /** El guion del modelo, o vacío sin key o si falla: entonces habla la plantilla. */
    private Optional<String> borrador(String hechosJson) {
        DeepInfraProperties props = deepInfra.getIfAvailable();
        ChatModel chat = modelo.getIfAvailable();
        if (props == null || !props.configured() || chat == null) {
            return Optional.empty();
        }
        try {
            String r = chat.complete(List.of(ChatMessage.system(Guion.INSTRUCCION), ChatMessage.user("HECHOS:\n" + hechosJson)));
            String limpio = r == null ? "" : r.replaceAll("[*#_`]", "").replaceAll("^[\"«“\\s]+|[\"»”\\s]+$", "").strip();
            return limpio.isEmpty() ? Optional.empty() : Optional.of(limpio);
        } catch (RuntimeException e) {
            log.warn("rendicion sin modelo fallo={}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    /** Un bloque por huella: si ya está en la cadena, no se repite. Sin datos personales (docs/legal.md). */
    private boolean sellar(Lugar lugar, String huella) {
        LedgerService cadena = ledger.getIfAvailable();
        Movimientos mov = movimientos.getIfAvailable();
        if (cadena == null || mov == null) {
            return false;
        }
        try {
            Integer ya = jdbc.queryForObject("SELECT count(*) FROM ledger_entries WHERE content LIKE ?", Integer.class,
                    "rendicion de cuentas | % | huella " + huella + " |%");
            if (ya != null && ya > 0) {
                return true;
            }
            cadena.append("rendicion de cuentas | %s | huella %s | estado %s".formatted(lugar.nombre(), huella, mov.huella()));
            return true;
        } catch (RuntimeException e) {
            log.warn("rendicion sin sello fallo={}", e.getClass().getSimpleName());
            return false;
        }
    }

    // ─── municipio ───

    record Lugar(String municipio, String departamento, String divipola) {

        String nombre() {
            return departamento.isBlank() ? municipio : municipio + ", " + departamento;
        }

        String clave() {
            return TipoReporte.normalizar(municipio);
        }

        String depto() {
            return TipoReporte.normalizar(departamento);
        }
    }

    /** «66001», «Pereira» o «Pereira, Risaralda». Sin una sola coincidencia, no se adivina. */
    Lugar resolver(String entrada) {
        String e = entrada == null ? "" : entrada.strip();
        if (e.isEmpty() || e.length() > MAXIMO_ENTRADA || e.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("escribe un municipio («Pereira, Risaralda») o su código DIVIPOLA de 5 dígitos");
        }
        if (e.matches("\\d{5}")) {
            List<String> nombres = jdbc.queryForList("""
                    SELECT municipio FROM zona_ayuda WHERE divipola = ?
                    UNION SELECT municipio FROM entrega WHERE divipola = ? LIMIT 1""", String.class, e, e);
            if (nombres.isEmpty()) {
                throw new NoSuchElementException("no tenemos datos del código DIVIPOLA " + e);
            }
            String nombre = nombres.getFirst();
            Optional<Ubicacion> u = Optional.ofNullable(municipios.getIfAvailable()).flatMap(m -> m.porNombre(nombre));
            return new Lugar(u.map(Ubicacion::municipio).orElse(nombre), u.map(Ubicacion::departamento).orElse(""), e);
        }
        Municipios lista = municipios.getIfAvailable();
        Lugar lugar;
        if (lista != null) {
            Ubicacion u = lista.porNombre(e).orElseThrow(() -> new NoSuchElementException(
                    "no reconozco el municipio «%s»: prueba con «municipio, departamento»".formatted(e)));
            lugar = new Lugar(u.municipio(), u.departamento(), null);
        } else {
            String[] partes = e.split(",", 2);
            lugar = new Lugar(partes[0].strip(), partes.length > 1 ? partes[1].strip() : "", null);
        }
        return new Lugar(lugar.municipio, lugar.departamento, divipolaDe(lugar));
    }

    /** El código sale de los datos de ayuda; con dos municipios del mismo nombre, null. */
    private String divipolaDe(Lugar lugar) {
        List<String> codigos = jdbc.query("SELECT DISTINCT divipola, municipio FROM zona_ayuda UNION SELECT DISTINCT divipola, municipio FROM entrega",
                        (rs, n) -> TipoReporte.normalizar(rs.getString("municipio")).equals(lugar.clave()) ? rs.getString("divipola") : null)
                .stream().filter(Objects::nonNull).distinct().toList();
        return codigos.size() == 1 ? codigos.getFirst() : null;
    }

    // ─── hechos ───

    /** Solo agregados, en orden fijo (la huella depende del JSON). Ningún nombre de persona ni de proveedor. */
    Map<String, Object> hechos(Lugar lugar) {
        Map<String, Object> h = new LinkedHashMap<>();
        h.put("municipio", lugar.municipio);
        h.put("departamento", lugar.departamento);
        h.put("divipola", lugar.divipola);
        h.put("emergencia", jdbc.queryForList("SELECT nombre FROM emergencia WHERE id = 1", String.class).stream()
                .findFirst().orElse(""));
        h.put("fecha_corte", Movimientos.hoy().format(FECHA));
        h.put("plataforma", plataforma(lugar));
        h.put("secop", secop(lugar));
        h.put("alertas_abiertas", alertas(lugar));
        h.put("reportes_ciudadanos", reportesCiudadanos(lugar));
        h.put("cobertura_ayuda", cobertura(lugar));
        h.put("nota", "Cifras agregadas del municipio. Una alerta es un riesgo en revisión, no una acusación; "
                + "un reporte ciudadano no está verificado.");
        return h;
    }

    private Map<String, Object> plataforma(Lugar lugar) {
        long aceptados = 0, valor = 0, revision = 0, valorRevision = 0, bloqueados = 0, valorBloqueado = 0;
        for (Map<String, Object> a : jdbc.queryForList("SELECT municipio, estado, valor FROM asignacion")) {
            if (!mismoMunicipio((String) a.get("municipio"), lugar)) {
                continue;
            }
            long v = ((Number) a.get("valor")).longValue();
            switch ((String) a.get("estado")) {
                case "aceptada" -> { aceptados++; valor += v; }
                case "revision" -> { revision++; valorRevision += v; }
                case "bloqueada" -> { bloqueados++; valorBloqueado += v; }
                default -> { }
            }
        }
        long facturas = 0, valorFacturas = 0;
        for (Map<String, Object> f : jdbc.queryForList("""
                SELECT f.total, a.municipio FROM factura f JOIN asignacion a ON a.id = f.asignacion_id
                WHERE f.estado = 'bloqueada'""")) {
            if (mismoMunicipio((String) f.get("municipio"), lugar)) {
                facturas++;
                valorFacturas += ((Number) f.get("total")).longValue();
            }
        }
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("contratos", aceptados);
        p.put("valor", valor);
        p.put("valor_texto", Guion.pesosTexto(valor));
        p.put("en_revision", revision);
        p.put("valor_en_revision", valorRevision);
        p.put("valor_en_revision_texto", Guion.pesosTexto(valorRevision));
        p.put("asignaciones_bloqueadas", bloqueados);
        p.put("facturas_retenidas", facturas);
        p.put("dinero_frenado", valorBloqueado + valorFacturas);
        p.put("dinero_frenado_texto", Guion.pesosTexto(valorBloqueado + valorFacturas));
        return p;
    }

    /** Del warehouse: si no está configurado o no responde, la rendición sale igual, sin SECOP. */
    private Map<String, Object> secop(Lugar lugar) {
        Map<String, Object> s = new LinkedHashMap<>();
        AnalisisService a = analisis.getIfAvailable();
        List<Map<String, Object>> todos;
        try {
            todos = a == null ? null : a.contratosSismo();
        } catch (RuntimeException e) {
            log.info("rendicion sin SECOP fallo={}", e.getClass().getSimpleName());
            todos = null;
        }
        if (todos == null) {
            s.put("disponible", false);
            return s;
        }
        BigDecimal valor = BigDecimal.ZERO, directa = BigDecimal.ZERO;
        long contratos = 0;
        for (Map<String, Object> c : todos) {
            boolean aqui = lugar.clave().equals(TipoReporte.normalizar((String) c.get("municipio")))
                    && (lugar.depto().isEmpty() || lugar.depto().equals(TipoReporte.normalizar((String) c.get("departamento"))));
            if (!aqui) {
                continue;
            }
            contratos++;
            BigDecimal v = c.get("valor") instanceof Number n ? new BigDecimal(n.toString()) : BigDecimal.ZERO;
            valor = valor.add(v);
            if (String.valueOf(c.get("modalidad")).toLowerCase(Locale.ROOT).contains("directa")) {
                directa = directa.add(v);
            }
        }
        long total = valor.setScale(0, RoundingMode.HALF_UP).longValue();
        s.put("disponible", true);
        s.put("contratos", contratos);
        s.put("valor", total);
        s.put("valor_texto", Guion.pesosTexto(total));
        s.put("porcentaje_directa", valor.signum() == 0 ? null
                : directa.multiply(BigDecimal.valueOf(100)).divide(valor, 0, RoundingMode.HALF_UP).longValue());
        return s;
    }

    private Map<String, Object> alertas(Lugar lugar) {
        Map<String, Long> porTipo = new LinkedHashMap<>();
        for (Map<String, Object> a : jdbc.queryForList("""
                SELECT al.tipo, s.municipio FROM alerta al
                LEFT JOIN factura f ON f.id = al.factura_id
                JOIN asignacion s ON s.id = COALESCE(al.asignacion_id, f.asignacion_id)
                WHERE al.estado = 'abierta'""")) {
            if (mismoMunicipio((String) a.get("municipio"), lugar)) {
                porTipo.merge((String) a.get("tipo"), 1L, Long::sum);
            }
        }
        List<Map<String, Object>> control = new ArrayList<>();
        porTipo.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .forEach(e -> {
                    Map<String, Object> t = new LinkedHashMap<>();
                    t.put("tipo", e.getKey());
                    t.put("abiertas", e.getValue());
                    control.add(t);
                });
        long ciudadanas = jdbc.queryForList("SELECT municipio, departamento FROM veeduria_alerta WHERE estado = 'abierta'")
                .stream().filter(v -> mismoLugar((String) v.get("municipio"), (String) v.get("departamento"), lugar)).count();
        long duplicadas = jdbc.queryForList("SELECT divipola, municipio FROM alerta_ayuda WHERE estado = 'abierta'").stream()
                .filter(d -> lugar.divipola != null ? lugar.divipola.equals(d.get("divipola"))
                        : lugar.clave().equals(TipoReporte.normalizar((String) d.get("municipio"))))
                .count();
        long previo = porTipo.values().stream().mapToLong(Long::longValue).sum();
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("total", previo + ciudadanas + duplicadas);
        a.put("control_previo", control);
        a.put("ciudadanas", ciudadanas);
        a.put("ayuda_duplicada", duplicadas);
        return a;
    }

    private long reportesCiudadanos(Lugar lugar) {
        return jdbc.queryForList("""
                        SELECT a.municipio, a.departamento, count(r.id) AS n FROM veeduria_alerta a
                        JOIN veeduria_reporte r ON r.alerta_id = a.id GROUP BY a.id, a.municipio, a.departamento""")
                .stream().filter(v -> mismoLugar((String) v.get("municipio"), (String) v.get("departamento"), lugar))
                .mapToLong(v -> ((Number) v.get("n")).longValue()).sum();
    }

    /** Hogares afectados frente a entregas, con el mismo índice del mapa de cobertura. Sin DIVIPOLA, null. */
    private Map<String, Object> cobertura(Lugar lugar) {
        if (lugar.divipola == null) {
            return null;
        }
        Map<String, Object> fila = jdbc.queryForMap("""
                SELECT (SELECT sum(hogares) FROM zona_ayuda WHERE divipola = ?) AS hogares,
                       (SELECT count(*) FROM entrega WHERE divipola = ?) AS entregas,
                       (SELECT count(DISTINCT beneficiario) FROM entrega WHERE divipola = ?) AS atendidos""",
                lugar.divipola, lugar.divipola, lugar.divipola);
        Integer hogares = fila.get("hogares") == null ? null : ((Number) fila.get("hogares")).intValue();
        long entregas = ((Number) fila.get("entregas")).longValue();
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("hogares_afectados", hogares);
        c.put("entregas", entregas);
        c.put("hogares_atendidos", ((Number) fila.get("atendidos")).longValue());
        c.put("indice", Cobertura.indice(entregas, hogares));
        c.put("estado", Cobertura.clasificar(entregas, hogares));
        return c;
    }

    // ─── utilidades ───

    /** «Pereira, Risaralda» o «Pereira»: el nombre igual y, si los dos lo dicen, el mismo departamento. */
    static boolean mismoMunicipio(String texto, Lugar lugar) {
        if (texto == null) {
            return false;
        }
        String[] partes = texto.split(",", 2);
        return mismoLugar(partes[0], partes.length > 1 ? partes[1] : "", lugar);
    }

    private static boolean mismoLugar(String municipio, String departamento, Lugar lugar) {
        if (!TipoReporte.normalizar(municipio).equals(lugar.clave())) {
            return false;
        }
        String depto = TipoReporte.normalizar(departamento);
        return depto.isEmpty() || lugar.depto().isEmpty() || depto.equals(lugar.depto());
    }

    private static <V> Map<String, V> lru(int maximo) {
        return new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, V> mayor) {
                return size() > maximo;
            }
        };
    }
}
