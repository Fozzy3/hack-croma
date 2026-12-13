package com.hackcroma.beneficiarios;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/** Cruce de beneficiarios entre actores. Se apaga entero con `modules.beneficiarios.enabled=false`. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ConditionalOnProperty(prefix = "modules.beneficiarios", name = "enabled", havingValue = "true", matchIfMissing = true)
public @interface BeneficiariosModule {
}
