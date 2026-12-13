package com.hackcroma.proveedores;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.hackcroma.proveedores.domain.HistorialSecop;
import com.hackcroma.proveedores.domain.RuesProcuraduria;
import com.hackcroma.proveedores.domain.Verificacion;
import com.hackcroma.proveedores.infrastructure.registro.RegistroOficial;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/** El orden de las fuentes: simulado para la demo; warehouse primero; Croma completa matrícula y Procuraduría. */
class RegistroOficialTest {

    private final HistorialSecop secop = mock(HistorialSecop.class);
    private final RuesProcuraduria croma = mock(RuesProcuraduria.class);

    private RegistroOficial registro(boolean conSecop, boolean conCroma) {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        if (conSecop) {
            beans.addBean("secop", secop);
        }
        if (conCroma) {
            beans.addBean("croma", croma);
        }
        ObjectProvider<HistorialSecop> s = beans.getBeanProvider(HistorialSecop.class);
        ObjectProvider<RuesProcuraduria> c = beans.getBeanProvider(RuesProcuraduria.class);
        return new RegistroOficial(s, c);
    }

    @Test
    void lasFicticiasSonSimuladasYNoSalenANingunaParte() {
        RegistroOficial r = registro(true, true);
        assertThat(r.consultar("999000005")).hasValueSatisfying(v -> {
            assertThat(v.fuente()).isEqualTo("simulado");
            assertThat(v.matricula()).isEqualTo(LocalDate.of(2026, 9, 20));
        });
        assertThat(r.consultar("999123456")).isEmpty();
        verifyNoInteractions(secop, croma);
    }

    @Test
    void laMatriculaDelWarehouseVaPrimeroYCromaSoloDaLaProcuraduria() {
        when(secop.consultar("900123456")).thenReturn(Optional.of(
                new Verificacion("SECOP y RUES", 3, LocalDate.of(2010, 1, 1), 0, 0, LocalDate.of(2026, 12, 1))));
        when(croma.antecedentes("900123456")).thenReturn(2);
        Verificacion v = registro(true, true).consultar("900123456").orElseThrow();
        assertThat(v.fuente()).isEqualTo("SECOP, RUES y Procuraduría");
        assertThat(v.matricula()).isEqualTo(LocalDate.of(2010, 1, 1));
        assertThat(v.sanciones()).isEqualTo(2);
        assertThat(v.contratos()).isEqualTo(3);
        verify(croma, never()).matricula(anyString());
    }

    @Test
    void sinMatriculaEnElWarehouseLaPideACroma() {
        when(secop.consultar("900123456")).thenReturn(Optional.of(new Verificacion("SECOP", 0, null, 0, 0, null)));
        when(croma.matricula("900123456")).thenReturn(Optional.of(LocalDate.of(2026, 10, 1)));
        Verificacion v = registro(true, true).consultar("900123456").orElseThrow();
        assertThat(v.fuente()).isEqualTo("SECOP, RUES (Croma) y Procuraduría");
        assertThat(v.matricula()).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(v.sanciones()).isZero();
    }

    @Test
    void sinWarehouseCromaSolaNoInventaContratos() {
        when(croma.matricula("900123456")).thenReturn(Optional.of(LocalDate.of(2001, 5, 5)));
        Verificacion v = registro(false, true).consultar("900123456").orElseThrow();
        assertThat(v.conSecop()).isFalse();
        assertThat(v.fuente()).isEqualTo("RUES (Croma) y Procuraduría");
    }

    @Test
    void siCromaFallaQuedaLoDelWarehouseYSiNadieRespondeVacio() {
        when(secop.consultar("900123456")).thenReturn(Optional.of(new Verificacion("SECOP", 5, null, 1, 0, null)));
        when(croma.matricula(anyString())).thenThrow(new IllegalStateException("timeout"));
        when(croma.antecedentes(anyString())).thenThrow(new IllegalStateException("timeout"));
        Verificacion v = registro(true, true).consultar("900123456").orElseThrow();
        assertThat(v.fuente()).isEqualTo("SECOP");
        assertThat(v.sanciones()).isNull();

        assertThat(registro(false, true).consultar("900123456")).isEmpty();
        assertThat(registro(false, false).consultar("900123456")).isEmpty();
    }
}
