package com.hackcroma.shared.croma;

import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Respuestas de Croma por NIT y fuente, guardadas en Postgres (tabla `croma_consulta`) durante 24 horas. Cada consulta
 * en vivo cuesta 10 créditos del plan: inscribir dos veces la misma empresa no paga dos veces. Los errores no se guardan.
 */
@Component
public class CromaCache {

    public static final Duration VIGENCIA = Duration.ofHours(24);

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final TransactionTemplate aparte;

    public CromaCache(JdbcTemplate jdbc, ObjectMapper json, PlatformTransactionManager tx) {
        this.jdbc = jdbc;
        this.json = json;
        // Transacción propia: si la inscripción se cae después, lo consultado (y pagado) no se pierde.
        this.aparte = new TransactionTemplate(tx);
        this.aparte.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Lo guardado si tiene menos de 24 horas; si no, `enVivo` y se guarda. Las excepciones de `enVivo` pasan tal cual. */
    public JsonNode consultar(String nit, String fuente, Supplier<JsonNode> enVivo) {
        List<String> guardada = jdbc.queryForList("""
                SELECT respuesta::text FROM croma_consulta
                WHERE nit = ? AND fuente = ? AND consultada_en > now() - make_interval(secs => ?)""",
                String.class, nit, fuente, VIGENCIA.toSeconds());
        if (!guardada.isEmpty()) {
            return json.readTree(guardada.getFirst());
        }
        JsonNode respuesta = enVivo.get();
        aparte.executeWithoutResult(t -> jdbc.update("""
                INSERT INTO croma_consulta (nit, fuente, respuesta, consultada_en) VALUES (?, ?, ?::jsonb, now())
                ON CONFLICT (nit, fuente) DO UPDATE SET respuesta = EXCLUDED.respuesta, consultada_en = EXCLUDED.consultada_en""",
                nit, fuente, json.writeValueAsString(respuesta)));
        return respuesta;
    }
}
