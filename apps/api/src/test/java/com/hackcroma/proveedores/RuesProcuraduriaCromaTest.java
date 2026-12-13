package com.hackcroma.proveedores;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.proveedores.domain.Verificacion;
import com.hackcroma.proveedores.infrastructure.registro.RuesProcuraduriaCroma;
import com.hackcroma.shared.Huella;
import com.hackcroma.shared.croma.CromaCache;
import com.hackcroma.shared.croma.CromaCliente;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** RUES y Procuraduría por Croma, con el HTTP simulado y la caché en la base de prueba. */
class RuesProcuraduriaCromaTest extends BaseDePrueba {

    private static final String BASE = "https://croma.prueba";

    @Autowired
    private CromaCache cache;

    private MockRestServiceServer servidor;
    private RuesProcuraduriaCroma croma;

    @BeforeEach
    void preparar() {
        jdbc.execute("TRUNCATE croma_consulta");
        RestClient.Builder builder = RestClient.builder();
        servidor = MockRestServiceServer.bindTo(builder).build();
        croma = new RuesProcuraduriaCroma(new CromaCliente(builder, "croma_test_123", BASE), cache);
    }

    @Test
    void laMatriculaSeConsultaUnaVezCada24Horas() {
        servidor.expect(requestTo(BASE + "/co/rues/entity-by-nit/v1")).andExpect(jsonPath("$.document_number").value("900123456"))
                .andRespond(withSuccess("""
                        {"data": {"found": true, "document_number": "900123456",
                          "entity": {"nit": "900123456", "name": "ACME SAS", "registration_status": "ACTIVA",
                                     "registration_date": "2026-10-01", "last_renewed_year": 2026}}}""", MediaType.APPLICATION_JSON));
        assertThat(croma.matricula("900123456")).contains(LocalDate.of(2026, 10, 1));
        // Segunda vez: sale de la caché; el servidor simulado fallaría con una petición de más.
        assertThat(croma.matricula("900123456")).contains(LocalDate.of(2026, 10, 1));
        servidor.verify();

        // Vencida, se vuelve a consultar.
        jdbc.update("UPDATE croma_consulta SET consultada_en = now() - interval '25 hours'");
        servidor.reset();
        servidor.expect(requestTo(BASE + "/co/rues/entity-by-nit/v1")).andRespond(withSuccess("""
                {"data": {"found": false, "document_number": "900123456", "entity": null}}""", MediaType.APPLICATION_JSON));
        assertThat(croma.matricula("900123456")).isEmpty();
        servidor.verify();
    }

    @Test
    void losAntecedentesDeLaProcuraduriaYLosErroresNoSeGuardan() {
        servidor.expect(requestTo(BASE + "/co/procuraduria/disciplinary-records/v1")).andRespond(withServerError());
        assertThatThrownBy(() -> croma.antecedentes("800197268")).isInstanceOf(RuntimeException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM croma_consulta", Long.class)).isZero();

        servidor.reset();
        servidor.expect(requestTo(BASE + "/co/procuraduria/disciplinary-records/v1"))
                .andExpect(jsonPath("$.document_type").value("NIT"))
                .andRespond(withSuccess("""
                        {"data": {"found": true, "document_number": "800197268", "has_records": true,
                          "status": "Registra sanciones", "records": [{"category": "Sanciones", "tables": []},
                                                                       {"category": "Inhabilidades", "tables": []}]}}""",
                        MediaType.APPLICATION_JSON));
        assertThat(croma.antecedentes("800197268")).isEqualTo(2);
        assertThat(croma.antecedentes("800197268")).as("desde la caché").isEqualTo(2);
        servidor.verify();
    }

    @Test
    void laCacheNoGuardaDatosDePersonas() {
        servidor.expect(requestTo(BASE + "/co/rues/entity-by-nit/v1")).andRespond(withSuccess("""
                {"data": {"found": true, "entity": {"name": "ACME SAS", "registration_date": "2026-10-01", "ciiu": "4290",
                  "commercial_address": "Calle 10 # 5-20", "email": "persona@correo.co",
                  "legal_representatives": [{"name": "Persona Uno", "document_number": "1.020.304.050"}],
                  "partners": [{"name": "Socia Dos", "identification": "79111222"}],
                  "phones": ["601 555 0101 / 3105550202"]}}}""", MediaType.APPLICATION_JSON));
        servidor.expect(requestTo(BASE + "/co/procuraduria/disciplinary-records/v1")).andRespond(withSuccess("""
                {"data": {"found": true, "has_records": true, "records": [{"category": "Sanciones", "detail": "Persona Tres"},
                  {"category": "Inhabilidades"}]}}""", MediaType.APPLICATION_JSON));
        var enVivo = croma.ficha("900123456");
        assertThat(croma.antecedentes("900123456")).isEqualTo(2);

        assertThat(String.join(" ", jdbc.queryForList("SELECT respuesta::text FROM croma_consulta", String.class)))
                .contains("ACME SAS").doesNotContain("Persona", "Socia", "correo", "304.050", "79111222", "555");
        // Y desde la caché se lee lo mismo que en vivo: las huellas no se vuelven a calcular.
        assertThat(enVivo).get().satisfies(f -> {
            assertThat(f.representantes()).containsExactly(Huella.documento("1020304050"));
            assertThat(f.socios()).containsExactly(Huella.documento("79111222"));
            assertThat(f.telefonos()).containsExactlyInAnyOrder(Huella.telefono("6015550101"), Huella.telefono("3105550202"));
            assertThat(f.ciiu()).isEqualTo("4290");
            assertThat(f.direccion()).isEqualTo("Calle 10 # 5-20");
        });
        assertThat(croma.ficha("900123456")).isEqualTo(enVivo);
        assertThat(croma.antecedentes("900123456")).isEqualTo(2);
        servidor.verify();
    }

    @Test
    void unaCedulaOUnaFicticiaNuncaSeEnvian() {
        assertThatThrownBy(() -> croma.matricula("1012345678")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> croma.antecedentes("999000001")).isInstanceOf(IllegalArgumentException.class);
        servidor.verify();
    }

    @Test
    void conAntecedentesEnLaProcuraduriaElProveedorVaARevision() {
        org.mockito.Mockito.when(registro.consultar("900123456")).thenReturn(Optional.of(new Verificacion(
                "SECOP, RUES y Procuraduría", 4, LocalDate.of(2015, 1, 10), 0, 0, LocalDate.of(2026, 12, 1), 1)));
        var p = proveedores.inscribir(solicitud("900123456", "Calle 99"), ROL);
        assertThat(p.estado()).isEqualTo("revision");
        assertThat(p.verificacion().sanciones()).isEqualTo(1);
        assertThat(jdbc.queryForList("SELECT tipo FROM alerta WHERE proveedor_id = ?", String.class, p.id()))
                .containsExactly("antecedentes_procuraduria");
    }
}
