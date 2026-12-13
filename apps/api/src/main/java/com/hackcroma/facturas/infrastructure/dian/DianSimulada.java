package com.hackcroma.facturas.infrastructure.dian;

import com.hackcroma.facturas.domain.VerificadorDian;
import com.hackcroma.shared.croma.ConCroma;
import java.util.Set;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

/**
 * No consulta a la DIAN. El final del CUFE decide: «0000» no existe, «ffff» está anulada, «e037» tiene endoso (factoring)
 * en RADIAN, «e031» tiene un reclamo y cualquier otro es válido. Es el verificador cuando no hay `CROMA_API_KEY`, y con
 * Croma sigue respondiendo por las empresas ficticias de la demo (NIT 999…), que no existen en la DIAN.
 */
@Component
@Conditional(ConCroma.SinCroma.class)
public class DianSimulada implements VerificadorDian {

    @Override
    public Consulta consultar(String cufe, String nit) {
        Estado estado = cufe.endsWith("0000") ? Estado.NO_EXISTE : cufe.endsWith("ffff") ? Estado.ANULADA : Estado.VALIDA;
        Set<String> eventos = cufe.endsWith("e037") ? Set.of("030", "032", "033", ENDOSO)
                : cufe.endsWith("e031") ? Set.of("030", RECLAMO) : Set.of();
        return new Consulta(estado, eventos, true);
    }
}
