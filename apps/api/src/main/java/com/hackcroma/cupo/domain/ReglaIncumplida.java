package com.hackcroma.cupo.domain;

/** Una regla del cupo impide la operación. `regla` es su código en docs/requerimientos.md. */
public class ReglaIncumplida extends RuntimeException {

    private final String regla;
    private final long faltante;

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
}
