package com.hackcroma.blockchain.infrastructure.tsa;

import com.hackcroma.blockchain.BlockchainModule;
import com.hackcroma.blockchain.domain.Tsa;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** RFC 3161 por HTTP (sección 3.4): POST con `application/timestamp-query`. Por defecto, la pública de DigiCert. */
@Component
@BlockchainModule
public class TsaHttp implements Tsa {

    /** Una respuesta normal pesa unos KB; más de esto no es un sello. */
    private static final int MAXIMO = 64 * 1024;

    private final String url;
    /** HTTP/1.1: el más compatible con los servidores de sellado. */
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    public TsaHttp(@Value("${sello.tsa-url:http://timestamp.digicert.com}") String url) {
        this.url = url;
    }

    @Override
    public byte[] sellar(byte[] solicitud) throws IOException {
        try {
            HttpRequest pedido = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/timestamp-query")
                    .header("Accept", "application/timestamp-reply")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(solicitud)).build();
            HttpResponse<byte[]> r = http.send(pedido, HttpResponse.BodyHandlers.ofByteArray());
            if (r.statusCode() != 200) {
                throw new IOException("la TSA respondió " + r.statusCode());
            }
            if (r.body().length > MAXIMO) {
                throw new IOException("la respuesta de la TSA es demasiado grande");
            }
            return r.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("se interrumpió la llamada a la TSA", e);
        } catch (IllegalArgumentException e) {
            throw new IOException("URL de la TSA inválida: " + url, e);
        }
    }

    @Override
    public String url() {
        return url;
    }
}
