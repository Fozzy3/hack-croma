package com.hackcroma.shared.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Qué puede hacer cada cargo: quien contrata no confirma lo recibido ni gira (docs/legal.md, «Los cargos»). En la demo el rol se elige en la página (`X-Rol`) y no autentica; en producción
 * saldrá del inicio de sesión de la entidad y esta tabla no cambia. Lo que no está aquí lo hace cualquier rol.
 */
@Configuration
public class RolesConfig implements WebMvcConfigurer {

    private static final List<String> ROLES = List.of("coordinador", "ordenador", "supervisor", "tesorero");

    private static final Map<String, List<String>> PERMISOS = Map.ofEntries(
            Map.entry("/actores", List.of("coordinador")),
            Map.entry("/rubros", List.of("coordinador")),
            Map.entry("/rubros/mover-puntos", List.of("coordinador")),
            Map.entry("/proveedores/politica", List.of("coordinador")),
            Map.entry("/compromisos/*/verificar", List.of("coordinador")),
            Map.entry("/facturas/*/llamadas", List.of("supervisor")),
            Map.entry("/facturas/*/llamadas/cerrar", List.of("supervisor")),
            Map.entry("/facturas/*/pagar", List.of("tesorero")),
            Map.entry("/facturas/*/recibido", List.of("supervisor")),
            Map.entry("/compromisos", List.of("ordenador")),
            Map.entry("/compromisos/*/retirar", List.of("ordenador")),
            Map.entry("/proveedores", List.of("ordenador")),
            Map.entry("/asignaciones", List.of("ordenador")),
            Map.entry("/asignaciones/*/anular", List.of("ordenador")),
            Map.entry("/facturas", List.of("ordenador")),
            Map.entry("/alertas/*/*", List.of("supervisor")),
            Map.entry("/cadena/sellos", List.of("coordinador", "supervisor")),
            Map.entry("/demo/redteam", List.of("coordinador", "supervisor")),
            Map.entry("/demo/redteam/propuestas/*/*", List.of("supervisor")));

    @Override
    public void addInterceptors(InterceptorRegistry registro) {
        PERMISOS.forEach((ruta, roles) -> registro.addInterceptor(new Permiso(roles)).addPathPatterns(ruta));
    }

    private record Permiso(List<String> roles) implements HandlerInterceptor {

        /** Un rol vacío o inventado sigue de largo: los servicios ya lo rechazan como dato inválido. */
        @Override
        public boolean preHandle(HttpServletRequest pedido, HttpServletResponse respuesta, Object destino) {
            String rol = pedido.getHeader("X-Rol");
            if ("POST".equals(pedido.getMethod()) && rol != null && ROLES.contains(rol) && !roles.contains(rol)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "eso lo hace el rol %s y estás como %s"
                        .formatted(String.join(" o ", roles), rol));
            }
            return true;
        }
    }
}
