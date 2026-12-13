package com.hackcroma.shared;

import static org.assertj.core.api.Assertions.assertThat;

import com.hackcroma.shared.croma.CromaMapper;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * El RUES por Croma para la red. Los nombres de representantes, socios y teléfonos son supuestos (Croma no los documenta):
 * se prueba que el mapper los lea con varias formas y que nunca deje pasar el dato, solo la huella.
 */
class CromaMapperRuesTest {

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void loDocumentadoSeLeeYLoQueFaltaQuedaVacio() {
        CromaMapper.Rues r = CromaMapper.rues(json.readTree("""
                {"found": true, "document_number": "900123456",
                 "entity": {"nit": "900123456", "name": "ACME SAS", "registration_status": "ACTIVA",
                            "registration_date": "2026-10-01", "last_renewed_year": 2026}}"""));
        assertThat(r.encontrada()).isTrue();
        assertThat(r.razonSocial()).isEqualTo("ACME SAS");
        assertThat(r.matricula()).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(r.ciiu()).isNull();
        assertThat(r.representantes()).isEmpty();
        assertThat(r.socios()).isEmpty();
        assertThat(r.telefonos()).isEmpty();
    }

    @Test
    void personasYTelefonosSalenComoHuella() {
        CromaMapper.Rues r = CromaMapper.rues(json.readTree("""
                {"found": true,
                 "entity": {"name": "ACME SAS", "registration_date": "2026-10-01",
                            "economic_activity": {"code": "F4290", "description": "Otras obras"},
                            "commercial_address": {"street": "Calle 10 # 5-20", "city": "Pereira"},
                            "legal_representatives": [{"name": "Persona Uno", "document_type": "CC", "document_number": "1.020.304.050"},
                                                      {"name": "Solo Nombre"}],
                            "partners": [{"name": "Socio", "identification": "79111222"}],
                            "phones": ["601 555 0101 / 3105550202", "abc"]}}"""));
        assertThat(r.ciiu()).isEqualTo("4290");
        assertThat(r.direccion()).isEqualTo("Calle 10 # 5-20");
        assertThat(r.representantes()).containsExactly(Huella.documento("1020304050"));
        assertThat(r.socios()).containsExactly(Huella.documento("79111222"));
        assertThat(r.telefonos()).containsExactlyInAnyOrder(Huella.telefono("6015550101"), Huella.telefono("3105550202"));
        assertThat(r.toString()).doesNotContain("1020304050").doesNotContain("Persona");
    }

    @Test
    void otrasFormasEnEspanolYUnObjetoSuelto() {
        CromaMapper.Rues r = CromaMapper.rues(json.readTree("""
                {"found": true,
                 "entity": [{"razon_social": "BETA LTDA", "ciiu": "6201",
                             "representante_legal": {"numero_identificacion": "52.333.444"},
                             "socios": ["1.111.222.333", "Fulano de Tal"],
                             "telefono_comercial_1": "+57 (604) 555 0303", "direccion": "Cra 7 # 12-34"}]}"""));
        assertThat(r.razonSocial()).isEqualTo("BETA LTDA");
        assertThat(r.ciiu()).isEqualTo("6201");
        assertThat(r.direccion()).isEqualTo("Cra 7 # 12-34");
        assertThat(r.representantes()).containsExactly(Huella.documento("52333444"));
        assertThat(r.socios()).as("un nombre sin documento no se compara").containsExactly(Huella.documento("1111222333"));
        assertThat(r.telefonos()).containsExactly(Huella.telefono("6045550303"));
    }

    @Test
    void sinEmpresaNoHayNada() {
        CromaMapper.Rues r = CromaMapper.rues(json.readTree("""
                {"found": false, "document_number": "900123456", "entity": null}"""));
        assertThat(r.encontrada()).isFalse();
        assertThat(r.representantes()).isEmpty();
    }

    /** Forma real de la respuesta, vista el 12 de diciembre de 2026, con datos inventados. */
    @Test
    void laFormaRealDeCroma() {
        CromaMapper.Rues r = CromaMapper.rues(json.readTree("""
                {"found": true, "document_number": "900123456",
                 "entity": {"nit": "900123456", "identification_class": "NIT", "name": "ACME SAS",
                            "legal_organization": "SOCIEDAD ANONIMA", "registration_date": "2026-10-01",
                            "primary_activity": {"code": "4711", "description": "Comercio"},
                            "ciiu_4": {"code": null, "description": null},
                            "commercial_address": null, "fiscal_address": "Calle 10 # 5-20",
                            "commercial_phones": ["6015550101"], "fiscal_phones": ["3105550202"]},
                 "related_parties": [
                   {"document_type": null, "document_number": "1020304050", "name": "Persona Uno", "role": "Representante Legal - Principal"},
                   {"document_type": null, "document_number": "79111222", "name": "Persona Dos", "role": "Socio"},
                   {"document_type": null, "document_number": "52333444", "name": "Persona Tres", "role": "Revisor Fiscal"}]}"""));
        assertThat(r.ciiu()).isEqualTo("4711");
        assertThat(r.direccion()).isEqualTo("Calle 10 # 5-20");
        assertThat(r.telefonos()).containsExactlyInAnyOrder(Huella.telefono("6015550101"), Huella.telefono("3105550202"));
        assertThat(r.representantes()).containsExactly(Huella.documento("1020304050"));
        assertThat(r.socios()).as("compartir revisor fiscal no es compartir dueño").containsExactly(Huella.documento("79111222"));
    }

    /** El RUES también busca cédulas: el mismo número puede ser de una persona que no tiene que ver con la empresa. */
    @Test
    void unaPersonaConElMismoNumeroNoEsLaEmpresa() {
        var data = json.readTree("""
                {"found": true, "entity": {"nit": "900123456", "identification_class": "CEDULA DE CIUDADANIA",
                 "legal_organization": "PERSONA NATURAL", "name": "Persona Uno", "registration_date": "2024-12-19"}}""");
        assertThat(CromaMapper.rues(data).encontrada()).isFalse();
        assertThat(CromaMapper.matricula(data)).isEmpty();
        assertThat(CromaMapper.ruesSinPersonas(data).toString()).doesNotContain("Persona");
    }
}
