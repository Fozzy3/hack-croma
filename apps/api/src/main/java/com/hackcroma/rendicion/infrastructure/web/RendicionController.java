package com.hackcroma.rendicion.infrastructure.web;

import com.hackcroma.rendicion.application.RendicionService;
import com.hackcroma.rendicion.application.RendicionService.Rendicion;
import java.util.NoSuchElementException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Rendición de cuentas por municipio. Contrato en docs/rendicion.md. Solo lee: no pide rol ni token. */
@RestController
@RequestMapping("/rendicion")
public class RendicionController {

    private final RendicionService rendicion;

    public RendicionController(RendicionService rendicion) {
        this.rendicion = rendicion;
    }

    /** `municipio`: «Pereira», «Pereira, Risaralda» o el código DIVIPOLA («66001»). */
    @GetMapping("/{municipio}")
    public Rendicion rendir(@PathVariable String municipio) {
        try {
            return rendicion.rendir(municipio);
        } catch (NoSuchElementException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        }
    }

    /** El MP3 de una rendición ya generada, por su huella. Vive en memoria: tras reiniciar, 404 hasta pedirla otra vez. */
    @GetMapping("/audio/{huella}")
    public ResponseEntity<byte[]> audio(@PathVariable String huella) {
        if (!huella.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("la huella son 64 caracteres hexadecimales");
        }
        byte[] mp3 = rendicion.audio(huella).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "no hay audio para esa huella: pide la rendición otra vez"));
        return ResponseEntity.ok().contentType(MediaType.valueOf("audio/mpeg"))
                .cacheControl(CacheControl.noCache()).body(mp3);
    }
}
