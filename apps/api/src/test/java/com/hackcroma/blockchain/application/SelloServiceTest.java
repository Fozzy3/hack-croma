package com.hackcroma.blockchain.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.blockchain.domain.Rfc3161Test;
import com.hackcroma.blockchain.domain.Tsa;
import com.hackcroma.blockchain.infrastructure.web.SelloController;
import com.hackcroma.shared.web.ApiErrorHandler;
import java.io.IOException;
import java.math.BigInteger;
import java.net.http.HttpConnectTimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** El sello externo con una TSA de mentira que devuelve la respuesta grabada. Nunca sale a la red. */
@SpringBootTest
class SelloServiceTest {

    @Autowired
    private SelloService sellos;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private LedgerService ledger;

    @Autowired
    private com.hackcroma.blockchain.domain.EstadoActual estado;

    @MockitoBean
    private Tsa tsa;

    private MockMvc mvc;

    @BeforeEach
    void limpiar() throws IOException {
        jdbc.execute("TRUNCATE sello_tiempo RESTART IDENTITY");
        when(tsa.url()).thenReturn("https://tsa.prueba/tsr");
        BigInteger nonce = Rfc3161Test.nonce();
        sellos.nonces = () -> nonce;
        mvc = MockMvcBuilders.standaloneSetup(new SelloController(sellos)).setControllerAdvice(new ApiErrorHandler()).build();
    }

    @Test
    void guardaElSelloYLoVuelveAVerificarAlListar() throws Exception {
        when(tsa.sellar(any())).thenReturn(Rfc3161Test.recurso("respuesta.tsr"));

        var sello = sellos.sellar(7L, Rfc3161Test.CABEZA, Rfc3161Test.HUELLA).orElseThrow();

        assertThat(sello.bloqueId()).isEqualTo(7L);
        assertThat(sello.mensaje()).isEqualTo("cadena " + Rfc3161Test.CABEZA + " | estado " + Rfc3161Test.HUELLA);
        assertThat(sello.verificacion().estado()).isEqualTo("verificado");
        assertThat(sello.verificacion().cadenaConfiable()).isNull();   // sin SELLO_TSA_CA en pruebas

        mvc.perform(get("/cadena/sellos")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].hashSellado").value(sello.hashSellado()))
                .andExpect(jsonPath("$[0].verificacion.estado").value("verificado"));
        mvc.perform(get("/cadena/sellos/{id}/tsr", sello.id())).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/timestamp-reply"))
                .andExpect(content().bytes(Rfc3161Test.recurso("respuesta.tsr")));
        mvc.perform(get("/cadena/sellos/999/tsr")).andExpect(status().isNotFound());
    }

    @Test
    void siAlguienCambiaLaHuellaGuardadaElSelloQuedaInvalido() throws Exception {
        when(tsa.sellar(any())).thenReturn(Rfc3161Test.recurso("respuesta.tsr"));
        long id = sellos.sellar(null, Rfc3161Test.CABEZA, Rfc3161Test.HUELLA).orElseThrow().id();

        jdbc.update("UPDATE sello_tiempo SET huella_estado = 'otra' WHERE id = ?", id);

        assertThat(sellos.buscar(id).orElseThrow().verificacion().estado()).isEqualTo("invalido");
    }

    @Test
    void sinRedNoSeGuardaNadaYLaApiDice503() throws Exception {
        when(tsa.sellar(any())).thenThrow(new HttpConnectTimeoutException("sin red"));

        assertThat(sellos.sellar()).isEmpty();
        mvc.perform(post("/cadena/sellos")).andExpect(status().isServiceUnavailable());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM sello_tiempo", Long.class)).isZero();
    }

    @Test
    void unaRespuestaQueNoSellaNuestroHashNoSeGuarda() throws Exception {
        when(tsa.sellar(any())).thenReturn(Rfc3161Test.recurso("respuesta.tsr"));

        // Otra cabeza: el token grabado sella otro hash.
        assertThat(sellos.sellar(null, "e".repeat(64), Rfc3161Test.HUELLA)).isEmpty();
        // Otro nonce: puede ser una respuesta repetida.
        sellos.nonces = () -> BigInteger.TEN;
        assertThat(sellos.sellar(null, Rfc3161Test.CABEZA, Rfc3161Test.HUELLA)).isEmpty();
        // Basura (una página de error con 200).
        when(tsa.sellar(any())).thenReturn("<html>".getBytes());
        assertThat(sellos.sellar()).isEmpty();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM sello_tiempo", Long.class)).isZero();
    }

    @Test
    void elProgramadoNoRepiteElMismoEstado() {
        assertThat(sellos.hayNovedad()).isTrue();
        String cabeza = ledger.chain().isEmpty() ? com.hackcroma.blockchain.domain.ChainHasher.GENESIS
                : ledger.chain().getLast().hash();
        jdbc.update("""
                INSERT INTO sello_tiempo (hash_cadena, huella_estado, hash_sellado, tsa_url, respuesta, serial, sellado_en)
                VALUES (?, ?, ?, 'x', '\\x00'::bytea, '01', now())""", cabeza, estado.huella(), "0".repeat(64));

        assertThat(sellos.hayNovedad()).isFalse();
    }
}
