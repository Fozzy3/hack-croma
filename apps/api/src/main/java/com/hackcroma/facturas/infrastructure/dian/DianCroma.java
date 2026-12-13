package com.hackcroma.facturas.infrastructure.dian;

import com.hackcroma.facturas.domain.VerificadorDian;
import com.hackcroma.shared.croma.ConCroma;
import com.hackcroma.shared.croma.CromaCliente;
import com.hackcroma.shared.croma.CromaMapper;
import com.hackcroma.shared.modo.ModoDatos;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

/**
 * La DIAN en vivo por medio de Croma (`POST /co/dian/electronic-document/v1`), con los eventos RADIAN de la factura.
 * Solo existe con `CROMA_API_KEY`. Las empresas ficticias de la demo (NIT 999…) siguen en la simulación.
 * Si Croma falla o tarda más de 5 s responde `SIN_RESPUESTA`: la factura no se aprueba, queda en revisión.
 */
@Component
@Conditional(ConCroma.class)
public class DianCroma implements VerificadorDian {

    static final String RUTA = "/co/dian/electronic-document/v1";
    private static final Logger LOG = LoggerFactory.getLogger(DianCroma.class);

    private final CromaCliente croma;
    private final DianSimulada demo;

    public DianCroma(CromaCliente croma, ModoDatos modo) {
        this.croma = croma;
        this.demo = new DianSimulada(modo);
    }

    /** Solo NIT de empresa (legal.md); las ficticias de la demo no existen en la DIAN. */
    @Override
    public boolean simulada(String nit) {
        return demo.simulada(nit) && sinDian(nit);
    }

    private static boolean sinDian(String nit) {
        return nit == null || nit.startsWith("999") || !nit.matches("[89]\\d{8}");
    }

    @Override
    public Consulta consultar(String cufe, String nit) {
        if (sinDian(nit)) {
            return demo.consultar(cufe, nit);
        }
        try {
            // Sin caché de Croma: un endoso o un reclamo pueden aparecer después de la primera consulta.
            CromaMapper.Dian d = CromaMapper.dian(croma.consultar(RUTA, Map.of("cufe", cufe, "document_number", nit, "cache", false)));
            Estado estado = !d.encontrada() ? Estado.NO_EXISTE : d.anulada() ? Estado.ANULADA : Estado.VALIDA;
            return new Consulta(estado, d.eventos(), false);
        } catch (RuntimeException e) {
            LOG.warn("la DIAN (Croma) no respondió por un CUFE: {}", e.getMessage());
            return Consulta.sinRespuesta();
        }
    }
}
