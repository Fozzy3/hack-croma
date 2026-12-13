package com.hackcroma.blockchain.infrastructure.tsa;

import static org.assertj.core.api.Assertions.assertThat;

import com.hackcroma.blockchain.domain.Rfc3161;
import java.math.BigInteger;
import java.security.SecureRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * Una llamada real a la TSA, solo a mano: SELLO_TSA_REAL=1 mvn test -Dtest=TsaRealTest.
 * Manda un hash al azar (ningún dato) a SELLO_TSA_URL o, si no está, a la de DigiCert.
 */
@EnabledIfEnvironmentVariable(named = "SELLO_TSA_REAL", matches = "1")
class TsaRealTest {

    @Test
    void laTsaPublicaSellaUnHashAlAzar() throws Exception {
        String url = System.getenv().getOrDefault("SELLO_TSA_URL", "http://timestamp.digicert.com");
        byte[] hash = new byte[32];
        new SecureRandom().nextBytes(hash);
        BigInteger nonce = new BigInteger(64, new SecureRandom());

        byte[] respuesta = new TsaHttp(url).sellar(Rfc3161.solicitud(hash, nonce));
        Rfc3161.Comprobacion c = Rfc3161.comprobar(respuesta, hash, nonce, null);

        System.out.println("TSA " + url + ": " + c);
        assertThat(c.hashCoincide()).isTrue();
        assertThat(c.nonceCoincide()).isTrue();
        assertThat(c.firmaValida()).isTrue();
        assertThat(c.valido()).isTrue();
    }
}
