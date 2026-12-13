package com.hackcroma.radar;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/**
 * Radar ciudadano contra entregas fantasma (QR por orden de entrega). Se apaga con `modules.radar.enabled=false`;
 * la regla F10 de FacturaService sigue mirando las alertas `entrega_fantasma` que ya estén abiertas (solo retiene esa factura).
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ConditionalOnProperty(prefix = "modules.radar", name = "enabled", havingValue = "true", matchIfMissing = true)
public @interface RadarModule {
}
