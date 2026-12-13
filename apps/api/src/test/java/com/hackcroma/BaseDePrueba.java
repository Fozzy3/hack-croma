package com.hackcroma;

import com.hackcroma.cupo.application.CupoService;
import com.hackcroma.cupo.domain.Asignacion;
import com.hackcroma.cupo.domain.SolicitudAsignacion;
import com.hackcroma.cupo.domain.PreciosReferencia;
import com.hackcroma.proveedores.application.ProveedorService;
import com.hackcroma.proveedores.domain.Proveedor;
import com.hackcroma.proveedores.domain.RegistroProveedores;
import com.hackcroma.proveedores.domain.SolicitudProveedor;
import com.hackcroma.proveedores.domain.Verificacion;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/** $1.000 M comprometidos, 30 % para Agua y un proveedor aprobado. */
@SpringBootTest
public abstract class BaseDePrueba {

    protected static final long M = 1_000_000;
    protected static final String ROL = "coordinador";

    @Autowired
    protected CupoService cupo;

    @Autowired
    protected ProveedorService proveedores;

    @Autowired
    protected JdbcTemplate jdbc;

    @MockitoBean
    protected PreciosReferencia precios;

    @MockitoBean
    protected RegistroProveedores registro;

    protected long estado;
    protected long agua;
    protected long proveedor;

    @BeforeEach
    void escenario() {
        jdbc.execute("""
                TRUNCATE llamada, alerta, recibido, factura, asignacion, proveedor, compromiso, actor, rubro, ledger_entries,
                    comparacion_colusion, croma_consulta
                RESTART IDENTITY CASCADE""");
        jdbc.update("UPDATE emergencia SET fecha_corte = '2999-12-31', maximo_tardio = ?", 100 * M);
        // Día 3 de la emergencia: las pruebas que no son de fases corren en la fase 1, sin endurecer nada.
        jdbc.update("UPDATE emergencia SET fecha_declaratoria = ?", com.hackcroma.shared.Movimientos.hoy().minusDays(2));
        when(precios.mediana(anyString(), anyString())).thenReturn(Optional.of(new PreciosReferencia.Referencia("Agua", M)));
        when(registro.consultar(anyString())).thenReturn(Optional.of(verificacion(4, 0)));
        estado = cupo.crearActor("Entidad de prueba", "publico", ROL);
        comprometer(estado, 1_000);
        agua = cupo.crearRubro("Agua", 3000, "", ROL);
        cupo.crearRubro("Albergue", 6000, "", ROL);
        proveedor = proveedores.inscribir(solicitud("999000001", "Calle 1"), ROL).id();
    }

    /** Un compromiso ya verificado: solo esos mueven los topes. */
    protected long comprometer(long actor, long millones) {
        long id = cupo.comprometer(actor, millones * M, "CDP de prueba", ROL);
        cupo.verificar(id, ROL);
        return id;
    }

    /** Una empresa sin nada que revisar. */
    protected static SolicitudProveedor solicitud(String nit, String direccion) {
        return new SolicitudProveedor(nit, "Empresa " + nit, LocalDate.of(2015, 1, 1), "3600", direccion, 4, true, false);
    }

    /** Coincide con {@link #solicitud} cuando son 4 contratos y 0 multas. */
    protected static Verificacion verificacion(int contratos, int multas) {
        return new Verificacion("SECOP y RUES", contratos, LocalDate.of(2015, 1, 10), multas, 0, LocalDate.of(2026, 12, 1));
    }

    protected Asignacion asignar(long proveedorId, long cantidad, long precio) {
        return cupo.asignar(new SolicitudAsignacion(estado, agua, proveedorId, "Pereira, Risaralda", "Agua en bloque",
                "unidad", cantidad, precio, "Resolución de prueba 001"), ROL);
    }

    protected Proveedor buscar(long id) {
        return proveedores.listar().stream().filter(p -> p.id() == id).findFirst().orElseThrow();
    }
}
