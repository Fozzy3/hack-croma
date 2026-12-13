package com.hackcroma.veeduria;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/** Veeduría ciudadana (reportes por el bot). Se apaga entera con `modules.veeduria.enabled=false`. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ConditionalOnProperty(prefix = "modules.veeduria", name = "enabled", havingValue = "true", matchIfMissing = true)
public @interface VeeduriaModule {
}
