package com.hackcroma.proveedores.infrastructure.registro;

import com.hackcroma.proveedores.domain.FichaRegistro;
import com.hackcroma.proveedores.domain.RuesProcuraduria;
import com.hackcroma.shared.croma.ConCroma;
import com.hackcroma.shared.croma.CromaCache;
import com.hackcroma.shared.croma.CromaCliente;
import com.hackcroma.shared.croma.CromaMapper;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

/**
 * RUES (`POST /co/rues/entity-by-nit/v1`) y Procuraduría (`POST /co/procuraduria/disciplinary-records/v1`) por medio de
 * Croma, con 24 horas de caché en Postgres. Solo existe con `CROMA_API_KEY`. Solo se envían NIT de empresa (legal.md).
 */
@Component
@Conditional(ConCroma.class)
public class RuesProcuraduriaCroma implements RuesProcuraduria {

    static final String RUES = "/co/rues/entity-by-nit/v1";
    static final String PROCURADURIA = "/co/procuraduria/disciplinary-records/v1";

    private final CromaCliente croma;
    private final CromaCache cache;

    public RuesProcuraduriaCroma(CromaCliente croma, CromaCache cache) {
        this.croma = croma;
        this.cache = cache;
    }

    @Override
    public Optional<LocalDate> matricula(String nit) {
        return CromaMapper.matricula(cache.consultar(empresa(nit), "rues",
                () -> CromaMapper.ruesSinPersonas(croma.consultar(RUES, Map.of("document_number", nit)))));
    }

    @Override
    public Optional<FichaRegistro> ficha(String nit) {
        CromaMapper.Rues r = CromaMapper.rues(cache.consultar(empresa(nit), "rues",
                () -> CromaMapper.ruesSinPersonas(croma.consultar(RUES, Map.of("document_number", nit)))));
        if (!r.encontrada()) {
            return Optional.empty();
        }
        return Optional.of(new FichaRegistro(nit, r.razonSocial(), r.matricula(), r.ciiu(), r.direccion(), r.representantes(),
                r.socios(), r.telefonos(), null, "RUES (Croma)"));
    }

    @Override
    public int antecedentes(String nit) {
        return CromaMapper.antecedentes(cache.consultar(empresa(nit), "procuraduria",
                () -> CromaMapper.antecedentesSinDetalle(
                        croma.consultar(PROCURADURIA, Map.of("document_number", nit, "document_type", "NIT")))));
    }

    /** Una cédula nunca sale del país (ley 1581, art. 26). */
    private static String empresa(String nit) {
        if (nit == null || !nit.matches("[89]\\d{8}") || RegistroSimulado.ficticia(nit)) {
            throw new IllegalArgumentException("a Croma solo se envían NIT reales de empresa");
        }
        return nit;
    }
}
