package com.hackcroma.proveedores.infrastructure.registro;

import com.hackcroma.proveedores.domain.HistorialSecop;
import com.hackcroma.proveedores.domain.RegistroProveedores;
import com.hackcroma.proveedores.domain.RuesProcuraduria;
import com.hackcroma.proveedores.domain.Verificacion;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Junta las fuentes de un proveedor. Las empresas ficticias de la demo (NIT 999…) responden desde el registro simulado y
 * no salen a ninguna parte. Las reales: SECOP desde el warehouse; la matrícula del warehouse si la tiene y si no del RUES
 * por Croma; y los antecedentes de la Procuraduría por Croma. Cada fuente que falla se omite; si ninguna responde, vacío.
 */
@Component
public class RegistroOficial implements RegistroProveedores {

    private static final Logger LOG = LoggerFactory.getLogger(RegistroOficial.class);

    private final ObjectProvider<HistorialSecop> secop;
    private final ObjectProvider<RuesProcuraduria> croma;

    public RegistroOficial(ObjectProvider<HistorialSecop> secop, ObjectProvider<RuesProcuraduria> croma) {
        this.secop = secop;
        this.croma = croma;
    }

    @Override
    public Optional<Verificacion> consultar(String nit) {
        if (RegistroSimulado.ficticia(nit)) {
            return RegistroSimulado.consultar(nit);
        }
        Verificacion historial = intentar("SECOP", () -> {
            HistorialSecop fuente = secop.getIfAvailable();
            return fuente == null ? null : fuente.consultar(nit).orElse(null);
        });
        RuesProcuraduria vivo = croma.getIfAvailable();
        LocalDate matricula = historial == null ? null : historial.matricula();
        boolean ruesDelWarehouse = matricula != null;
        if (matricula == null && vivo != null) {
            matricula = intentar("RUES", () -> vivo.matricula(nit).orElse(null));
        }
        Integer sanciones = vivo == null ? null : intentar("Procuraduría", () -> vivo.antecedentes(nit));

        List<String> fuentes = new ArrayList<>();
        if (historial != null) {
            fuentes.add("SECOP");
        }
        if (matricula != null) {
            fuentes.add(ruesDelWarehouse ? "RUES" : "RUES (Croma)");
        }
        if (sanciones != null) {
            fuentes.add("Procuraduría");
        }
        if (fuentes.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(historial == null
                ? new Verificacion(nombrar(fuentes), 0, matricula, 0, 0, null, sanciones)
                : new Verificacion(nombrar(fuentes), historial.contratos(), matricula, historial.multas(), historial.mismaDireccion(),
                        historial.corte(), sanciones));
    }

    /** «SECOP», «SECOP y RUES», «SECOP, RUES y Procuraduría». */
    static String nombrar(List<String> fuentes) {
        if (fuentes.size() == 1) {
            return fuentes.getFirst();
        }
        return String.join(", ", fuentes.subList(0, fuentes.size() - 1)) + " y " + fuentes.getLast();
    }

    private static <T> T intentar(String fuente, java.util.function.Supplier<T> consulta) {
        try {
            return consulta.get();
        } catch (RuntimeException e) {
            LOG.warn("{} no respondió por un proveedor: {}", fuente, e.getMessage());
            return null;
        }
    }
}
