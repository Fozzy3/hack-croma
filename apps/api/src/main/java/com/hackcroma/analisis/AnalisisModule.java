package com.hackcroma.analisis;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/** Motor de análisis sobre el data warehouse de datos abiertos. Se apaga con `modules.analisis.enabled=false`. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ConditionalOnProperty(prefix = "modules.analisis", name = "enabled", havingValue = "true", matchIfMissing = true)
public @interface AnalisisModule {
}
