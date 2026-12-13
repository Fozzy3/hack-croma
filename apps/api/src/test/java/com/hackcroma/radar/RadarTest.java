package com.hackcroma.radar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.hackcroma.BaseDePrueba;
import com.hackcroma.alertas.application.AlertaService;
import com.hackcroma.alertas.domain.Alerta;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.blockchain.domain.Block;
import com.hackcroma.cupo.domain.ReglaIncumplida;
import com.hackcroma.facturas.application.FacturaService;
import com.hackcroma.facturas.domain.Factura;
import com.hackcroma.facturas.domain.SolicitudFactura;
import com.hackcroma.facturas.domain.SolicitudRecibido;
import com.hackcroma.radar.application.RadarService;
import com.hackcroma.radar.application.RadarService.Enlaces;
import com.hackcroma.radar.domain.CodigoQr;
import com.hackcroma.veeduria.application.VeeduriaService;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import com.hackcroma.radar.infrastructure.web.RadarController;
import com.hackcroma.shared.web.ApiErrorHandler;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** QR opaco por entrega, respuestas de la comunidad, foto limpia y la alerta entrega_fantasma que frena con F10. */
// Las mismas propiedades de VeeduriaTest: comparten el contexto de Spring (y sus conexiones). El umbral es el de
// siempre (3), sin enlace de Telegram y con la web local.
@TestPropertySource(properties = {"veeduria.token=token-de-prueba", "veeduria.limite-por-hora=5"})
class RadarTest extends BaseDePrueba {

    private static final LocalDate DIA = LocalDate.of(2026, 8, 20);
    /** Centro de Pereira en DIVIPOLA. */
    private static final double LAT = 4.80123;
    private static final double LON = -75.72345;

    @Autowired
    private RadarService radar;

    @Autowired
    private FacturaService facturas;

    @Autowired
    private AlertaService alertas;

    @Autowired
    private VeeduriaService veeduria;

    @Autowired
    private LedgerService ledger;

    @Autowired
    private RadarController controlador;

    private MockMvc mvc;

    private long contrato;
    private Factura factura;

    @BeforeEach
    void entregaConRecibido() {
        mvc = MockMvcBuilders.standaloneSetup(controlador).setControllerAdvice(new ApiErrorHandler()).build();
        jdbc.execute("TRUNCATE veeduria_reporte, veeduria_alerta, entrega_foto RESTART IDENTITY CASCADE");
        contrato = asignar(proveedor, 100, M).id();     // Pereira, Risaralda
        factura = facturas.registrar(new SolicitudFactura(contrato, "999000001", "F-1", cufe(1), DIA, 40, M, null, null), ROL);
        facturas.recibir(factura.id(), new SolicitudRecibido("Acueducto municipal", DIA, 40, "Remisión 10"), "supervisor");
    }

    private String token(long asignacion) {
        String web = radar.enlaces(asignacion).web();
        return web.substring(web.lastIndexOf('/') + 1);
    }

    @Test
    void elTokenEsOpacoYLaBaseSoloGuardaSuHuella() throws Exception {
        Enlaces e = radar.enlaces(contrato);
        String token = token(contrato);
        assertThat(token).matches("[a-z2-7]{26}");
        assertThat(e.web()).isEqualTo("http://localhost:4200/confirmar/" + token);
        assertThat(e.telegram()).as("sin TELEGRAM_BOT_USUARIO no hay enlace").isNull();
        assertThat(radar.enlaces(contrato).web()).as("el mismo QR al reimprimir").isEqualTo(e.web());
        String fila = jdbc.queryForObject("SELECT row(q.*)::text FROM entrega_qr q", String.class);
        assertThat(fila).doesNotContain(token);

        // El PNG se lee de vuelta y es el enlace, nada más.
        BufferedImage png = ImageIO.read(new ByteArrayInputStream(CodigoQr.png(e.web())));
        int[] pixeles = png.getRGB(0, 0, png.getWidth(), png.getHeight(), null, 0, png.getWidth());
        String leido = new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(
                new RGBLuminanceSource(png.getWidth(), png.getHeight(), pixeles)))).getText();
        assertThat(leido).isEqualTo(e.web());
        assertThat(CodigoQr.svg(e.web())).startsWith("<svg").doesNotContain("asignaci").doesNotContain(token);

        // Rotar invalida el viejo.
        Enlaces nuevo = radar.rotar(contrato, ROL);
        assertThat(nuevo.web()).isNotEqualTo(e.web());
        assertThatThrownBy(() -> radar.leer(token, "10.0.0.1")).isInstanceOfSatisfying(ResponseStatusException.class,
                x -> assertThat(x.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void laPaginaPublicaNoDiceIdsNiProveedor() throws Exception {
        String token = token(contrato);
        mvc.perform(get("/entregas/confirmar/" + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.item").value("Agua en bloque"))
                .andExpect(jsonPath("$.municipio").value("Pereira, Risaralda"))
                .andExpect(jsonPath("$.proveedor").doesNotExist())
                .andExpect(jsonPath("$.asignacionId").doesNotExist());
        mvc.perform(get("/entregas/confirmar/no-es-un-token")).andExpect(status().isNotFound());
        // El QR para imprimir pide un rol.
        mvc.perform(get("/entregas/qr/" + contrato + ".png")).andExpect(status().isForbidden());
        mvc.perform(get("/entregas/qr/" + contrato + ".png").header("X-Rol", "coordinador"))
                .andExpect(status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .content().contentType(MediaType.IMAGE_PNG));
    }

    @Test
    void tresNoLlegoAbrenUnaAlertaPrioritariaYRetienenSoloEsaFactura() {
        long otroContrato = asignar(proveedor, 100, M).id();
        Factura otra = facturas.registrar(new SolicitudFactura(otroContrato, "999000001", "F-2", cufe(2), DIA, 10, M, null, null), ROL);
        String token = token(contrato);

        radar.responder(token, "no_llego", "web", "10.0.0.1", null, "10.0.0.1");
        radar.responder(token, "llego", "web", "10.0.0.2", null, "10.0.0.2");
        radar.responder(token, "no_llego", "web", "10.0.0.3", null, "10.0.0.3");
        assertThat(abiertas()).as("dos personas no bastan").isEmpty();
        // La misma persona otra vez no cuenta.
        assertThatThrownBy(() -> radar.responder(token, "no_llego", "web", "10.0.0.1", null, "10.0.0.1"))
                .isInstanceOfSatisfying(ResponseStatusException.class, x -> assertThat(x.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        radar.responder(token, "no_llego", "web", "10.0.0.4", null, "10.0.0.4");

        List<Alerta> abiertas = abiertas();
        assertThat(abiertas).extracting(Alerta::tipo).containsExactly("entrega_fantasma");
        assertThat(abiertas.getFirst().facturaId()).isEqualTo(factura.id());
        assertThat(abiertas.getFirst().evidencia()).contains("3 personas distintas", "F10");
        assertThat(facturas.buscar(factura.id()).nivel()).isEqualTo("rojo");

        // El pago de esa factura queda retenido; el de otro contrato del mismo proveedor no lo frena F10.
        assertThatThrownBy(() -> facturas.pagar(factura.id(), ROL))
                .isInstanceOfSatisfying(ReglaIncumplida.class, e -> assertThat(e.regla()).isEqualTo("F10"));
        assertThatThrownBy(() -> facturas.pagar(otra.id(), ROL))
                .isInstanceOfSatisfying(ReglaIncumplida.class, e -> assertThat(e.regla()).isNotEqualTo("F10"));
        // Y va primero en la bandeja del supervisor.
        assertThat(alertas.listar().getFirst().tipo()).isEqualTo("entrega_fantasma");
        assertThat(ledger.verify().valid()).isTrue();

        // El supervisor la resuelve: F10 ya no frena esa factura (quedan los pendientes de siempre).
        alertas.resolver(abiertas.getFirst().id(), true, "falso_positivo", "Fuimos a la vereda y el agua sí llegó", "supervisor");
        assertThatThrownBy(() -> facturas.pagar(factura.id(), ROL))
                .isInstanceOfSatisfying(ReglaIncumplida.class, e -> assertThat(e.regla()).isNotEqualTo("F10"));
        // Y no se vuelve a abrir sola con la misma entrega.
        radar.responder(token, "no_llego", "web", "10.0.0.5", null, "10.0.0.5");
        assertThat(abiertas()).isEmpty();
    }

    @Test
    void laVeeduriaDelMunicipioSumaYLaMismaPersonaCuentaUnaVez() {
        veeduria.reportar(new VeeduriaService.Pedido("En mi vereda no llegó el agua", LAT, LON, null, "telegram", "chat-1"));
        veeduria.reportar(new VeeduriaService.Pedido("aquí tampoco llegó nada", LAT, LON, null, "telegram", "chat-2"));
        // chat-1 responde también por el QR desde el bot: es la misma persona.
        radar.responder(token(contrato), "no_llego", "telegram", "chat-1", null, null);
        assertThat(abiertas()).isEmpty();
        // Un reporte de otro municipio no suma.
        veeduria.reportar(new VeeduriaService.Pedido("no llegó nada", null, null, "Armenia, Quindío", "telegram", "chat-3"));
        assertThat(abiertas()).isEmpty();
        veeduria.reportar(new VeeduriaService.Pedido("nunca llegó la ayuda", LAT, LON, null, "telegram", "chat-4"));
        assertThat(abiertas()).extracting(Alerta::tipo).containsExactly("entrega_fantasma");
        assertThat(abiertas().getFirst().evidencia()).contains("3 personas distintas", "1 por el QR", "3 por la veeduría");
    }

    @Test
    void sinRecibidoNoHayAlertaHastaQueAlguienLoFirma() {
        long sinRecibir = asignar(proveedor, 100, M).id();
        Factura f = facturas.registrar(new SolicitudFactura(sinRecibir, "999000001", "F-3", cufe(3), DIA, 10, M, null, null), ROL);
        String token = token(sinRecibir);
        for (int i = 1; i <= 3; i++) {
            radar.responder(token, "no_llego", "web", "10.1.0." + i, null, "10.1.0." + i);
        }
        assertThat(abiertas()).as("la factura no dice que se recibió").isEmpty();
        facturas.recibir(f.id(), new SolicitudRecibido("Acueducto", DIA, 10, "Remisión 11"), "supervisor");
        assertThat(abiertas()).extracting(Alerta::facturaId).containsExactly(f.id());
    }

    @Test
    void cadaRespuestaSeSellaSoloConSuHuellaYLaFotoSaleLimpia() throws Exception {
        String token = token(contrato);
        ByteArrayOutputStream jpg = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(64, 48, BufferedImage.TYPE_INT_RGB), "jpg", jpg);
        String foto = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(jpg.toByteArray());

        mvc.perform(post("/entregas/confirmar/" + token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"respuesta\":\"incompleto\",\"foto\":\"%s\"}".formatted(foto)).with(r -> {
                            r.setRemoteAddr("10.2.0.1");
                            return r;
                        }))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ticket").value("RC-000001"))
                .andExpect(jsonPath("$.foto").value(true));
        // El bot con un token que no coincide.
        mvc.perform(post("/entregas/confirmar/" + token).header("X-Veeduria-Token", "otro").contentType(MediaType.APPLICATION_JSON)
                .content("{\"respuesta\":\"llego\",\"respondente\":\"chat-9\"}")).andExpect(status().isUnauthorized());

        Map<String, Object> fila = jdbc.queryForMap("SELECT respondente, huella, foto_id FROM entrega_confirmacion");
        assertThat((String) fila.get("respondente")).doesNotContain("10.2.0.1").hasSize(64);
        Block ultimo = ledger.chain().getLast();
        assertThat(ultimo.content()).startsWith("radar respuesta #1 | huella " + fila.get("huella"))
                .doesNotContain("incompleto").doesNotContain("10.2.0.1").doesNotContain("asignaci");

        long fotoId = ((Number) fila.get("foto_id")).longValue();
        mvc.perform(get("/entregas/fotos/" + fotoId)).andExpect(status().isForbidden());
        mvc.perform(get("/entregas/fotos/" + fotoId).header("X-Rol", "supervisor")).andExpect(status().isOk());

        // El resumen para funcionarios va con k-anonimato.
        Map<String, Object> resumen = radar.resumen().getFirst();
        assertThat(resumen.get("incompleto")).isEqualTo("<5");
        assertThat(resumen.get("fotos")).isEqualTo("<5");
    }

    @Test
    void rechazaRespuestasInvalidas() {
        String token = token(contrato);
        assertThatThrownBy(() -> radar.responder(token, "quizas", "web", "10.3.0.1", null, "10.3.0.1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> radar.responder(token, "llego", "web", "10.3.0.1", "GIF89a".getBytes(), "10.3.0.1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM entrega_confirmacion", Long.class)).isZero();
    }

    private List<Alerta> abiertas() {
        return alertas.listar().stream().filter(a -> a.estado().equals("abierta")).toList();
    }

    private static String cufe(int n) {
        return "%096x".formatted(n);
    }
}
