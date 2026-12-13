package com.hackcroma.reputacion;

import static org.assertj.core.api.Assertions.assertThat;

import com.hackcroma.reputacion.domain.Reputacion;
import org.junit.jupiter.api.Test;

/** Las cuentas de la reputación, sin base de datos. */
class ReputacionReglasTest {

    @Test
    void cadaVeredictoPesaDistintoYLaEntregaIncompletaSegunLoQueFalto() {
        assertThat(Reputacion.porLlamada("no_recibio", 4L, 0L)).isEqualTo(-15);
        assertThat(Reputacion.porLlamada("atributo_distinto", 4L, 4L)).isEqualTo(-8);
        assertThat(Reputacion.porLlamada("confirmado", 4L, 4L)).isEqualTo(1);
        assertThat(Reputacion.porLlamada("entrega_incompleta", 4L, 2L)).as("falta la mitad").isEqualTo(-10);
        assertThat(Reputacion.porLlamada("entrega_incompleta", 10L, 9L)).as("falta poco").isEqualTo(-6);
        assertThat(Reputacion.porLlamada("entrega_incompleta", 10L, 1L)).as("falta casi todo").isEqualTo(-14);
        assertThat(Reputacion.porLlamada("entrega_incompleta", null, null)).as("sin cantidad: lo del medio").isEqualTo(-10);
        assertThat(Reputacion.porLlamada(null, 4L, 4L)).isZero();
    }

    @Test
    void sinCotejoElVeredictoSaleDeLaRespuesta() {
        assertThat(Reputacion.veredicto(null, "no")).isEqualTo("no_recibio");
        assertThat(Reputacion.veredicto(null, "incompleto")).isEqualTo("entrega_incompleta");
        assertThat(Reputacion.veredicto(null, "si")).isEqualTo("confirmado");
        assertThat(Reputacion.veredicto(null, "no_sabe")).isNull();
        assertThat(Reputacion.veredicto("atributo_distinto", "si")).isEqualTo("atributo_distinto");
    }

    @Test
    void elReporteCiudadanoPesaPocoYOtroNoCuenta() {
        assertThat(Reputacion.porReporte("no_llego")).isEqualTo(-2);
        assertThat(Reputacion.porReporte("cobro_indebido")).isEqualTo(-2);
        assertThat(Reputacion.porReporte("otro")).isZero();
    }

    @Test
    void elFactorBajaEnLineaEntre80Y50YEnCriticoEsCero() {
        assertThat(Reputacion.factorPb(100)).isEqualTo(10_000);
        assertThat(Reputacion.factorPb(80)).isEqualTo(10_000);
        assertThat(Reputacion.factorPb(79)).isEqualTo(9_833);
        assertThat(Reputacion.factorPb(65)).isEqualTo(7_500);
        assertThat(Reputacion.factorPb(50)).isEqualTo(5_000);
        assertThat(Reputacion.factorPb(49)).isZero();
        assertThat(Reputacion.maximo(22_000_000, 67)).isEqualTo(17_232_600);
        assertThat(Reputacion.aplicar(100, 1)).as("no pasa de 100").isEqualTo(100);
        assertThat(Reputacion.aplicar(5, -15)).as("no baja de 0").isZero();
    }
}
