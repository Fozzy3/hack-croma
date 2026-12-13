package com.hackcroma.cupo.application;

import com.hackcroma.cupo.domain.Asignacion;
import com.hackcroma.cupo.domain.Fase;
import com.hackcroma.cupo.domain.SolicitudAsignacion;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * «Día de la emergencia»: evalúa una asignación como si se pidiera en `fecha`, con todas las reglas y el
 * estado real del cupo, y deshace la transacción. No guarda nada: ni la asignación, ni sus alertas, ni
 * el bloque de la cadena. Sirve para mostrar que el mismo contrato pasa el día 3 y se frena el mes 8.
 */
@Service
public class SimuladorFases {

    private final CupoService cupo;
    private final FasesUrgencia fases;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public SimuladorFases(CupoService cupo, FasesUrgencia fases, JdbcTemplate jdbc, PlatformTransactionManager manager) {
        this.cupo = cupo;
        this.fases = fases;
        this.jdbc = jdbc;
        this.tx = new TransactionTemplate(manager);
    }

    /** `estado` y `regla` como los daría POST /asignaciones ese día; `alertas` las que abriría. */
    public record Simulacion(Fase fase, String estado, String regla, long faltante, String mensaje,
                             List<Map<String, Object>> alertas) {
    }

    /** Siempre como actor: es quien pide el gasto. */
    public Simulacion simular(SolicitudAsignacion s, LocalDate fecha) {
        Fase fase = fases.fase(fecha);
        return tx.execute(estado -> {
            estado.setRollbackOnly();
            TransactionSynchronizationManager.bindResource(FasesUrgencia.SIMULACION, Boolean.TRUE);
            try {
                Asignacion a = cupo.asignar(s, "ordenador", fase.fecha());
                List<Map<String, Object>> alertas = jdbc.queryForList(
                        "SELECT tipo, evidencia FROM alerta WHERE asignacion_id = ? ORDER BY id", a.id());
                return new Simulacion(fase, a.estado(), a.regla(), a.faltante(),
                        a.regla() == null ? null : CupoService.mensaje(a.regla()), alertas);
            } finally {
                TransactionSynchronizationManager.unbindResource(FasesUrgencia.SIMULACION);
            }
        });
    }
}
