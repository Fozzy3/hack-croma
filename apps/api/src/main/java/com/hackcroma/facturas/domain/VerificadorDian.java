package com.hackcroma.facturas.domain;

/** Estado de una factura electrónica ante la DIAN. El reto pide simularlo; la consulta real entra por aquí. */
public interface VerificadorDian {

    enum Estado { VALIDA, NO_EXISTE, ANULADA }

    Estado consultar(String cufe);
}
