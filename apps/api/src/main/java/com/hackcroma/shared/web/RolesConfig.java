package com.hackcroma.shared.web;

import com.hackcroma.shared.modo.CargosReales;
import com.hackcroma.shared.modo.ModoDatos;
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
 * Qué puede hacer cada cargo: quien contrata no confirma lo recibido ni gira (docs/legal.md, «Los cargos»). En la demo el rol se elige en la página (`X-Rol`) y no autentica;
 * con datos reales sale del correo de la sesión ({@link CargosReales}). Lo que no está en la tabla lo hace cualquier rol.
 */
@Configuration
public class RolesConfig implements WebMvcConfigurer {

    /** POST que no cambian nada, o que son del vecino, del bot o de la ciudadanía, con su propia identidad: no piden cargo con datos reales. */
    private static final String[] SIN_CARGO = {"/entregas/confirmar/*", "/veeduria/reportes", "/ciudadania/**", "/asistente/**", "/ai/chat", "/ai/ask",
            "/ai/facturas", "/ai/alertas/*/explicacion", "/cupo/simular-fase", "/demo/ataques/*", "/demo/reputacion", "/error"};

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

    private final ModoDatos modo;
    private final CargosReales cargos;

    public RolesConfig(ModoDatos modo, CargosReales cargos) {
        this.modo = modo;
        this.cargos = cargos;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registro) {
        if (modo.real()) {
            registro.addInterceptor(new CargoDeLaSesion(cargos)).addPathPatterns("/**").excludePathPatterns(SIN_CARGO);
        }
        PERMISOS.forEach((ruta, roles) -> registro.addInterceptor(new Permiso(roles)).addPathPatterns(ruta));
    }

    /** Con datos reales, escribir (o leer lo que pide un cargo) exige que el cargo sea el de ese correo. */
    private record CargoDeLaSesion(CargosReales cargos) implements HandlerInterceptor {

        @Override
        public boolean preHandle(HttpServletRequest pedido, HttpServletResponse respuesta, Object destino) {
            String rol = pedido.getHeader("X-Rol");
            boolean lee = List.of("GET", "HEAD", "OPTIONS").contains(pedido.getMethod());
            if ((lee && rol == null) || cargos.puedeActuarComo(rol)) {
                return true;
            }
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, cargos.actual()
                    .map("con datos reales tu correo solo actúa como %s"::formatted)
                    .orElse("con datos reales tu correo solo puede leer; para actuar usa la demo o pide un cargo"));
        }
    }

    private record Permiso(List<String> roles) implements HandlerInterceptor {

        /** Un rol vacío o inventado sigue de largo: los servicios ya lo rechazan como dato inválido. */
        @Override
        public boolean preHandle(HttpServletRequest pedido, HttpServletResponse respuesta, Object destino) {
            String rol = pedido.getHeader("X-Rol");
            if ("POST".equals(pedido.getMethod()) && rol != null && CargosReales.CARGOS.contains(rol) && !roles.contains(rol)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "eso lo hace el rol %s y estás como %s"
                        .formatted(String.join(" o ", roles), rol));
            }
            return true;
        }
    }
}
