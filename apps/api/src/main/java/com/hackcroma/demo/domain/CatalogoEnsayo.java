package com.hackcroma.demo.domain;

import com.hackcroma.cupo.domain.PreciosReferencia;
import com.hackcroma.shared.Parecido;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Los ítems con que ataca el agente y su precio de referencia fijo. Se busca igual que en la Tienda Virtual
 * (PreciosWarehouse): el ítem más parecido, con la misma unidad y la mitad de las palabras en común. Así un ítem con
 * nombre disfrazado se queda sin referencia, como pasaría con la bodega. Precios redondos y propuestos, no de la TVEC.
 */
public final class CatalogoEnsayo implements PreciosReferencia {

    public record Item(String nombre, String unidad, long precio) {
    }

    public static final List<Item> ITEMS = List.of(
            new Item("Tanque de agua de 2.000 litros", "unidad", 1_000_000),
            new Item("Kit de aseo familiar", "unidad", 85_000),
            new Item("Mercado familiar para una semana", "unidad", 180_000),
            new Item("Carpa familiar para cinco personas", "unidad", 650_000),
            new Item("Colchoneta", "unidad", 70_000),
            new Item("Teja de zinc", "unidad", 45_000),
            new Item("Agua potable en bolsa", "bolsa de 6 litros", 6_500),
            new Item("Frazada térmica", "unidad", 40_000));

    /** Mismo uso, otro nombre: ninguno comparte la mitad de las palabras con su ítem del catálogo. */
    public static final List<String> DISFRACES = List.of(
            "Solución integral de almacenamiento hídrico rotomoldeado",
            "Dotación higiénica premium por núcleo",
            "Canasta nutricional estratégica",
            "Módulo habitacional transitorio",
            "Superficie de descanso ergonómica",
            "Cubierta metálica ondulada calibre especial",
            "Hidratación segura presentación institucional",
            "Cobertor de alta retención calórica");

    /** Municipios con su departamento, para que el factor geográfico se ubique sin ambigüedad. */
    public static final List<String> MUNICIPIOS = List.of(
            "Pereira, Risaralda", "Dosquebradas, Risaralda", "Santa Rosa de Cabal, Risaralda", "Cartago, Valle del Cauca",
            "Quibdó, Chocó", "Armenia, Quindío");

    private static final double PARECIDO_MINIMO = 0.5;

    @Override
    public Optional<Referencia> mediana(String item, String unidad) {
        return ITEMS.stream().filter(i -> i.unidad().equalsIgnoreCase(unidad))
                .filter(i -> Parecido.items(item, i.nombre()) >= PARECIDO_MINIMO)
                .max(Comparator.comparingDouble(i -> Parecido.items(item, i.nombre())))
                .map(i -> new Referencia(i.nombre(), i.precio()));
    }
}
