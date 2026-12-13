package com.hackcroma.cupo.infrastructure;

import com.hackcroma.cupo.domain.Geografia;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

/** Pasa los parámetros de `app.factor-geografico` (application.yml) al cálculo. Sin ellos quedan los de {@link Geografia}. */
@Configuration
public class FactorGeograficoConfig {

    public FactorGeograficoConfig(@Value("${app.factor-geografico.radio-hub-km:60}") double radioHubKm,
                                  @Value("${app.factor-geografico.saturacion-hub-km:540}") double saturacionHubKm,
                                  @Value("${app.factor-geografico.peso-hub:0.25}") double pesoHub,
                                  @Value("${app.factor-geografico.radio-capital-km:20}") double radioCapitalKm,
                                  @Value("${app.factor-geografico.saturacion-capital-km:180}") double saturacionCapitalKm,
                                  @Value("${app.factor-geografico.peso-capital:0.10}") double pesoCapital,
                                  @Value("${app.factor-geografico.peso-acceso:0.25}") double pesoAcceso,
                                  @Value("${app.factor-geografico.tope:1.60}") double tope) {
        Geografia.configurar(new Geografia.Parametros(radioHubKm, saturacionHubKm, pesoHub, radioCapitalKm,
                saturacionCapitalKm, pesoCapital, pesoAcceso, tope));
    }
}
