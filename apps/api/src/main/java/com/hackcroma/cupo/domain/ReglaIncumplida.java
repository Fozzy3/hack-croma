package com.hackcroma.cupo.domain;

/** Una regla del cupo impide la operación. `regla` es su código en docs/requerimientos.md. */
public class ReglaIncumplida extends RuntimeException {

    private final String regla;
    private final long faltante;
    private String entidad;
    private Long entidadId;

    public ReglaIncumplida(String regla, String mensaje, long faltante) {
        super(mensaje);
        this.regla = regla;
        this.faltante = faltante;
    }

    public String regla() {
        return regla;
    }

    public long faltante() {
        return faltante;
    }

    /**
     * Sobre qué fila cayó el bloqueo («asignacion» o «factura»). Solo lo usa el radar de intentos bloqueados
     * para saber el monto, el actor y el proveedor; no cambia la respuesta HTTP.
     */
    public ReglaIncumplida sobre(String entidad, long id) {
        this.entidad = entidad;
        this.entidadId = id;
        return this;
    }

    public String entidad() {
        return entidad;
    }

    public Long entidadId() {
        return entidadId;
    }
}
