package com.hackcroma.shared.croma;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

/**
 * Croma se prende solo con `croma.api-key` con valor. No sirve {@code @ConditionalOnProperty}: la clave vacía
 * ({@code CROMA_API_KEY=}) también cuenta como presente.
 */
public class ConCroma implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        return StringUtils.hasText(context.getEnvironment().getProperty("croma.api-key"));
    }

    /** Lo contrario: el respaldo simulado existe solo cuando Croma no está. */
    public static class SinCroma implements Condition {

        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return !StringUtils.hasText(context.getEnvironment().getProperty("croma.api-key"));
        }
    }
}
