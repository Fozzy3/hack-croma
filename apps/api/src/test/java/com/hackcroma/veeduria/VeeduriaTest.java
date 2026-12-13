package com.hackcroma.veeduria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.veeduria.application.VeeduriaService;
import com.hackcroma.veeduria.application.VeeduriaService.Pedido;
import com.hackcroma.veeduria.application.VeeduriaService.Recibo;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.server.ResponseStatusException;

/** Reportes ciudadanos contra la base de pruebas: municipio, deduplicado, límite, privacidad y sello. */
@TestPropertySource(properties = {"veeduria.token=token-de-prueba", "veeduria.limite-por-hora=5"})
class VeeduriaTest extends BaseDePrueba {

    /** Centro de Pereira en DIVIPOLA: 4.805, -75.7197. */
    private static final double LAT = 4.80123;
    private static final double LON = -75.72345;

    @Autowired
    private VeeduriaService veeduria;

    @Autowired
    private LedgerService ledger;

    @BeforeEach
    void limpiar() {
        jdbc.execute("TRUNCATE veeduria_reporte, veeduria_alerta RESTART IDENTITY CASCADE");
        jdbc.update("DELETE FROM geo_features WHERE category = 'municipio'");
    }

    @AfterEach
    void sinPoligonos() {
        jdbc.update("DELETE FROM geo_features WHERE category = 'municipio'");
    }

    private Recibo reportar(String texto, String quien) {
        return veeduria.reportar(new Pedido(texto, LAT, LON, null, "telegram", quien));
    }

    @Test
    void ubicaPorElCentroMasCercanoSinPoligonos() {
        Recibo r = reportar("En mi vereda no llegó nada", "chat-1");
        assertThat(r.municipio()).isEqualTo("Pereira");
        assertThat(r.departamento()).isEqualTo("Risaralda");
        assertThat(r.resolucion()).isEqualTo("centroide");
        assertThat(r.tipo()).isEqualTo("no_llego");
        assertThat(r.ticket()).isEqualTo("VC-000001");
        assertThat(r.nueva()).isTrue();
    }

    @Test
    void ubicaPorPoligonoSiGeoLoTiene() {
        // Un cuadrado de prueba que cubre el punto y se llama distinto, para saber que salió de PostGIS.
        jdbc.update("""
                INSERT INTO geo_features (name, category, geom, properties) VALUES ('Vereda de Prueba', 'municipio',
                  ST_SetSRID(ST_GeomFromText('POLYGON((-75.8 4.7, -75.6 4.7, -75.6 4.9, -75.8 4.9, -75.8 4.7))'), 4326),
                  '{"departamento":"Risaralda","divipola":"66999"}')""");
        Recibo r = reportar("no llegó nada", "chat-1");
        assertThat(r.municipio()).isEqualTo("Vereda de Prueba");
        assertThat(r.resolucion()).isEqualTo("poligono");
    }

    @Test
    void ubicaPorNombreOFallaSinAdivinar() {
        Recibo r = veeduria.reportar(new Pedido("faltaron mercados", null, null, "pereira, RISARALDA", "whatsapp", "chat-1"));
        assertThat(r.municipio()).isEqualTo("Pereira");
        assertThat(r.resolucion()).isEqualTo("declarado");
        assertThat(r.tipo()).isEqualTo("incompleto");
        // En medio del océano no hay municipio; un nombre que no existe tampoco.
        assertThatThrownBy(() -> veeduria.reportar(new Pedido("no llegó", 0.0, -30.0, null, "telegram", "chat-1")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> veeduria.reportar(new Pedido("no llegó", null, null, "Ciudad Gótica", "telegram", "chat-1")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void enlazaLosContratosDelMunicipio() {
        asignar(proveedor, 10, 50_000);   // BaseDePrueba asigna en «Pereira, Risaralda»
        Recibo r = reportar("no llegó el agua", "chat-1");
        assertThat(r.contratos()).isEqualTo(1);
        assertThat(r.valor()).isEqualTo(500_000);
        Map<String, Object> alerta = veeduria.alertas().getFirst();
        assertThat(alerta.get("principales").toString()).contains("Agua en bloque", "plataforma");
        assertThat(alerta.get("verificado")).isEqualTo(false);
    }

    @Test
    void deduplicaPorMunicipioYTipoEn24Horas() {
        Recibo a = reportar("no llegó nada", "vecino-1");
        Recibo b = reportar("aquí tampoco llegó nada, nunca llegaron", "vecino-2");
        Recibo c = reportar("otra vez: no llegó", "vecino-2");
        assertThat(b.alerta()).isEqualTo(a.alerta());
        assertThat(c.alerta()).isEqualTo(a.alerta());
        assertThat(b.nueva()).isFalse();
        assertThat(c.reportes()).isEqualTo(3);
        assertThat(c.vecinos()).isEqualTo(2);   // vecino-2 reportó dos veces

        Recibo otroTipo = reportar("las tejas llegaron rotas", "vecino-1");
        assertThat(otroTipo.alerta()).isNotEqualTo(a.alerta());

        // Pasadas 24 horas, el mismo tipo abre otra alerta.
        jdbc.update("UPDATE veeduria_alerta SET abierta_en = now() - interval '25 hours' WHERE id = ?", a.alerta());
        assertThat(reportar("sigue sin llegar nada", "vecino-3").alerta()).isNotIn(a.alerta(), otroTipo.alerta());

        List<Map<String, Object>> mapa = veeduria.porMunicipio();
        assertThat(mapa).hasSize(1);
        assertThat(mapa.getFirst().get("reportes")).isEqualTo(5L);
        assertThat(mapa.getFirst().get("vecinos")).isEqualTo(3L);
    }

    @Test
    void limitaPorPersona() {
        for (int i = 0; i < 5; i++) {
            reportar("no llegó nada " + i, "insistente");
        }
        assertThatThrownBy(() -> reportar("no llegó nada otra vez", "insistente"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
        // Otra persona sí puede.
        assertThat(reportar("no llegó nada", "otra").reportes()).isEqualTo(6);
        // Y por otro canal el mismo número es otra persona: el HMAC incluye el canal.
        assertThat(veeduria.reportar(new Pedido("no llegó", LAT, LON, null, "whatsapp", "insistente")).reportes()).isEqualTo(7);
    }

    @Test
    void noGuardaIdsNiTelefonosNiElPuntoExacto() {
        String chat = "telegram:987654321";
        Recibo r = reportar("no llegó nada, llamen al 3001234567 o a ana@correo.co", chat);

        String reportes = String.join("\n", jdbc.queryForList("SELECT row(r.*)::text FROM veeduria_reporte r", String.class));
        String alertas = String.join("\n", jdbc.queryForList("SELECT row(a.*)::text FROM veeduria_alerta a", String.class));
        String cadena = String.join("\n", jdbc.queryForList("SELECT content FROM ledger_entries", String.class));
        for (String todo : List.of(reportes, alertas, cadena)) {
            assertThat(todo).doesNotContain("987654321", "3001234567", "ana@correo.co", "4.80123", "-75.72345");
        }
        assertThat(jdbc.queryForObject("SELECT reportante FROM veeduria_reporte", String.class)).matches("[0-9a-f]{64}");
        assertThat(jdbc.queryForObject("SELECT lat::text || ',' || lon::text FROM veeduria_reporte", String.class))
                .isEqualTo("4.80,-75.72");
        // Las lecturas públicas tampoco devuelven el HMAC.
        assertThat(veeduria.alertas().toString()).doesNotContain("reportante", jdbc.queryForObject(
                "SELECT reportante FROM veeduria_reporte", String.class));

        // El reporte queda sellado con su huella y la cadena sigue íntegra.
        assertThat(cadena).contains("veeduria reporte #" + r.reporte(), "huella " + r.huella());
        assertThat(ledger.verify().valid()).isTrue();
    }

    @Test
    void sinTextoUtilNoHayReporte() {
        assertThatThrownBy(() -> reportar("  ", "chat-1")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> veeduria.reportar(new Pedido("no llegó", LAT, LON, null, "fax", "chat-1")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> veeduria.reportar(new Pedido("no llegó", LAT, LON, null, "telegram", null)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
