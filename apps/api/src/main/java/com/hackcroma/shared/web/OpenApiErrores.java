package com.hackcroma.shared.web;

import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Publica el catálogo de errores en OpenAPI, sacado del enum para que no se desactualice. */
@Configuration
class OpenApiErrores {

    @Bean
    OpenApiCustomizer errores() {
        StringSchema codigo = new StringSchema();
        Arrays.stream(CodigoError.values()).map(CodigoError::codigo).forEach(codigo::addEnumItem);
        codigo.setDescription(Arrays.stream(CodigoError.values())
                .map(c -> "- `%s` (%d): %s".formatted(c.codigo(), c.http, c.descripcion)).collect(Collectors.joining("\n")));
        Schema<Object> error = new Schema<>().type("object")
                .addProperty("error", new StringSchema().description("Texto para mostrar. Puede cambiar: no se decide por él."))
                .addProperty("codigo", codigo)
                .addProperty("details", new Schema<>().type("object").description("En un bloqueo: `regla` y `faltante` en pesos."));
        return api -> {
            api.getComponents().addSchemas("Error", error);
            ApiResponse respuesta = new ApiResponse().description("Error").content(new Content().addMediaType("application/json",
                    new MediaType().schema(new Schema<>().$ref("#/components/schemas/Error"))));
            api.getPaths().values().forEach(p -> p.readOperations().forEach(o -> o.getResponses().addApiResponse("default", respuesta)));
        };
    }
}
