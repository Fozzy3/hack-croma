package com.hackcroma.asistente.application;

import com.hackcroma.asistente.domain.Eslabon;
import com.hackcroma.asistente.domain.Veredicto;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * El guardrail en cadena: corre los eslabones en orden y el primero que bloquea, decide. Si todos
 * dejan pasar, la fuente es el último que alcanzó a opinar. Uno que falla o se pasa de su
 * presupuesto se salta: la pregunta sigue con el prompt acotado, que también la protege.
 */
public class CadenaGuardia {

    private static final Logger log = LoggerFactory.getLogger(CadenaGuardia.class);

    private final List<Eslabon> eslabones;
    private final ExecutorService hilos = Executors.newVirtualThreadPerTaskExecutor();

    public CadenaGuardia(List<Eslabon> eslabones) {
        this.eslabones = List.copyOf(eslabones);
    }

    /** `ms` es lo que tardó toda la cadena. */
    public record Resultado(Veredicto veredicto, String fuente, long ms) {
    }

    public Resultado evaluar(String texto) {
        long inicio = System.nanoTime();
        String fuente = eslabones.isEmpty() ? "reglas" : eslabones.getFirst().fuente();
        for (Eslabon e : eslabones) {
            if (!e.activo()) {
                continue;
            }
            Veredicto v = correr(e, texto);
            if (v == null) {
                continue;
            }
            fuente = e.fuente();
            if (v.bloqueado()) {
                return new Resultado(v, fuente, ms(inicio));
            }
        }
        return new Resultado(Veredicto.PASA, fuente, ms(inicio));
    }

    /** Null = el eslabón no alcanzó a decidir. */
    private Veredicto correr(Eslabon e, String texto) {
        if (e.presupuesto().isZero()) {
            return e.evaluar(texto);
        }
        CompletableFuture<Veredicto> tarea = CompletableFuture.supplyAsync(() -> e.evaluar(texto), hilos);
        try {
            return tarea.get(e.presupuesto().toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException ex) {
            tarea.cancel(true);
            log.info("el guardrail {} se pasó de {} ms; sigue la cadena", e.fuente(), e.presupuesto().toMillis());
            return null;
        } catch (ExecutionException ex) {
            log.warn("el guardrail {} falló; sigue la cadena: {}", e.fuente(), ex.getCause().toString());
            return null;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private static long ms(long inicio) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - inicio);
    }
}
