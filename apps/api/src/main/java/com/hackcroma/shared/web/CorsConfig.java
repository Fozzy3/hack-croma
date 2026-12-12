package com.hackcroma.shared.web;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

/**
 * El front vive en otro dominio que el back (api.*), así que sin esto el browser
 * bloquea cada fetch. Los orígenes vienen del .env para no recompilar al cambiar de
 * dominio. Va como filtro, antes que los demás: si no, sus errores (401, 413, 429)
 * salen sin CORS y la página solo ve «no se pudo contactar la API». Con credenciales,
 * porque la cookie de sesión del proxy tiene que viajar también a api.*.
 */
@Configuration
public class CorsConfig {

    @Bean
    FilterRegistrationBean<CorsFilter> cors(@Value("${app.cors-origins}") String csv) {
        CorsConfiguration reglas = new CorsConfiguration();
        reglas.setAllowedOrigins(List.of(csv.split("\\s*,\\s*")));
        reglas.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        reglas.addAllowedHeader("*");
        reglas.setAllowCredentials(true);
        reglas.setExposedHeaders(List.of("Retry-After", "Idempotent-Replayed"));
        reglas.setMaxAge(1800L);
        UrlBasedCorsConfigurationSource rutas = new UrlBasedCorsConfigurationSource();
        rutas.registerCorsConfiguration("/**", reglas);
        FilterRegistrationBean<CorsFilter> filtro = new FilterRegistrationBean<>(new CorsFilter(rutas));
        filtro.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        return filtro;
    }
}
