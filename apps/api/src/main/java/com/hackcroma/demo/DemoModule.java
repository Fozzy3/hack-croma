package com.hackcroma.demo;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/**
 * «Ataca el sistema»: cinco fraudes inspirados en casos reales que corren contra los servicios de verdad, dentro de un
 * simulacro que se descarta al terminar. Se apaga con `modules.demo.enabled=false` (MODULE_DEMO=false).
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ConditionalOnProperty(prefix = "modules.demo", name = "enabled", havingValue = "true", matchIfMissing = true)
public @interface DemoModule {
}
