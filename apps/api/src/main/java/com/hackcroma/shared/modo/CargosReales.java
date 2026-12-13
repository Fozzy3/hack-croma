package com.hackcroma.shared.modo;

import com.hackcroma.shared.Identidad;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Quién puede escribir con datos reales y con qué cargo: `CARGOS_REALES=ana@entidad.gov.co:supervisor,…`. Un correo tiene
 * un solo cargo, así nadie aprueba lo que pidió; quien no está solo lee. `*` es cualquier cargo y es solo para la carga
 * inicial. Una entrada mal escrita no deja arrancar: mejor eso que dejar a alguien con un cargo que no es.
 */
@Component
public class CargosReales {

    public static final List<String> CARGOS = List.of("coordinador", "ordenador", "supervisor", "tesorero");
    private static final String TODOS = "*";

    private final Map<String, String> porCorreo = new HashMap<>();

    public CargosReales(@Value("${kupo.cargos:}") String lista) {
        for (String entrada : lista.split(",")) {
            if (entrada.isBlank()) {
                continue;
            }
            String[] p = entrada.strip().toLowerCase(Locale.ROOT).split(":");
            if (p.length != 2 || p[0].isBlank() || !(CARGOS.contains(p[1]) || TODOS.equals(p[1]))
                    || porCorreo.put(p[0], p[1]) != null) {
                throw new IllegalArgumentException("CARGOS_REALES va como correo:cargo, con un solo cargo por correo (%s)"
                        .formatted(String.join(", ", CARGOS)));
            }
        }
    }

    /** El cargo de quien hace la petición. Vacío: solo lee. */
    public Optional<String> actual() {
        return Identidad.actual().map(porCorreo::get);
    }

    public boolean puedeActuarComo(String cargo) {
        return cargo != null && CARGOS.contains(cargo) && actual().filter(c -> c.equals(TODOS) || c.equals(cargo)).isPresent();
    }
}
