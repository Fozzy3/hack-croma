package com.hackcroma.facturas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.hackcroma.facturas.domain.VerificadorDian.Consulta;
import com.hackcroma.facturas.domain.VerificadorDian.Estado;
import com.hackcroma.facturas.infrastructure.dian.DianCroma;
import com.hackcroma.shared.croma.CromaCliente;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** La DIAN por Croma con el HTTP simulado: formato de docs.usecroma.com. */
class DianCromaTest {

    private static final String URL = "https://croma.prueba/co/dian/electronic-document/v1";
    private static final String CUFE = "a".repeat(96);

    private MockRestServiceServer servidor;
    private DianCroma dian;

    @BeforeEach
    void preparar() {
        RestClient.Builder builder = RestClient.builder();
        servidor = MockRestServiceServer.bindTo(builder).build();
        dian = new DianCroma(new CromaCliente(builder, "croma_test_123", "https://croma.prueba"), new com.hackcroma.shared.modo.ModoDatos("demo"));
    }

    @Test
    void leeLosEventosRadianYDetectaElEndoso() {
        servidor.expect(requestTo(URL)).andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer croma_test_123"))
                .andExpect(jsonPath("$.cufe").value(CUFE))
                .andExpect(jsonPath("$.document_number").value("900123456"))
                .andExpect(jsonPath("$.cache").value(false))
                .andRespond(withSuccess("""
                        {"data": {"found": true, "cufe": "%s", "validations": [{"name": "Documento no anulado", "result": "ok"}],
                          "events": [{"code": "030", "name": "Acuse de recibo"},
                                     {"code": "032", "name": "Recibo del bien o prestación del servicio"},
                                     {"code": 37, "name": "Endoso en propiedad", "description": "037 · Endoso en propiedad"}]}}
                        """.formatted(CUFE), MediaType.APPLICATION_JSON));
        Consulta c = dian.consultar(CUFE, "900123456");
        assertThat(c.estado()).isEqualTo(Estado.VALIDA);
        assertThat(c.eventos()).containsExactly("030", "032", "037");
        assertThat(c.endosada()).isTrue();
        assertThat(c.reclamada()).isFalse();
        assertThat(c.simulada()).isFalse();
        servidor.verify();
    }

    @Test
    void elReclamoYLaAnulacion() {
        servidor.expect(requestTo(URL)).andRespond(withSuccess("""
                {"data": {"found": true, "events": [{"code": "031", "name": "Reclamo de la factura electrónica de venta"}]}}""",
                MediaType.APPLICATION_JSON));
        assertThat(dian.consultar(CUFE, "900123456").reclamada()).isTrue();

        servidor.reset();
        servidor.expect(requestTo(URL)).andRespond(withSuccess("""
                {"data": {"found": true, "validations": [{"name": "Estado", "result": "error", "detail": "Documento anulado"}]}}""",
                MediaType.APPLICATION_JSON));
        assertThat(dian.consultar(CUFE, "900123456").estado()).isEqualTo(Estado.ANULADA);
    }

    @Test
    void siNoLaEncuentraNoExiste() {
        servidor.expect(requestTo(URL)).andRespond(withSuccess("""
                {"data": {"found": false, "cufe": "%s", "events": []}}""".formatted(CUFE), MediaType.APPLICATION_JSON));
        assertThat(dian.consultar(CUFE, "900123456").estado()).isEqualTo(Estado.NO_EXISTE);
    }

    @Test
    void unErrorOUnTrabajoPendienteNoApruebanNada() {
        servidor.expect(ExpectedCount.once(), requestTo(URL)).andRespond(withServerError());
        assertThat(dian.consultar(CUFE, "900123456").estado()).isEqualTo(Estado.SIN_RESPUESTA);

        servidor.reset();
        servidor.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.ACCEPTED).contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"job": {"id": "j1", "status": "running"}, "data": null}"""));
        assertThat(dian.consultar(CUFE, "900123456").estado()).isEqualTo(Estado.SIN_RESPUESTA);

        servidor.reset();
        servidor.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.PAYMENT_REQUIRED).contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"error": {"type": "billing_error", "code": "plan_limit_reached", "message": "sin créditos"}}"""));
        assertThat(dian.consultar(CUFE, "900123456").estado()).isEqualTo(Estado.SIN_RESPUESTA);
    }

    @Test
    void lasFicticiasDeLaDemoNoSalenACroma() {
        // Sin expectativas: cualquier llamada HTTP haría fallar la prueba.
        Consulta c = dian.consultar("b".repeat(92) + "e037", "999000001");
        assertThat(c.simulada()).isTrue();
        assertThat(dian.simulada("999000001")).isTrue();
        assertThat(dian.simulada("899999061")).isFalse();
        assertThat(c.endosada()).isTrue();
        assertThat(dian.consultar("0".repeat(96), "999000001").estado()).isEqualTo(Estado.NO_EXISTE);
        servidor.verify();
    }
}
