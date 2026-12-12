package com.hackcroma.facturas.infrastructure.dian;

import com.hackcroma.facturas.domain.VerificadorDian;
import org.springframework.stereotype.Component;

/** No consulta a la DIAN. El final del CUFE decide: «0000» no existe, «ffff» está anulada y cualquier otro es válido. */
@Component
public class DianSimulada implements VerificadorDian {

    @Override
    public Estado consultar(String cufe) {
        return cufe.endsWith("0000") ? Estado.NO_EXISTE : cufe.endsWith("ffff") ? Estado.ANULADA : Estado.VALIDA;
    }
}
