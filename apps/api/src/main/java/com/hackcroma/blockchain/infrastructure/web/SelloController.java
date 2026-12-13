package com.hackcroma.blockchain.infrastructure.web;

import com.hackcroma.blockchain.BlockchainModule;
import com.hackcroma.blockchain.application.SelloService;
import com.hackcroma.blockchain.application.SelloService.Sello;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Sellos de tiempo externos (RFC 3161) de la cabeza de la cadena. Sellar a mano lo hace el coordinador o el
 * supervisor (RolesConfig); además se sella solo cada hora si hubo movimientos.
 */
@RestController
@RequestMapping("/cadena/sellos")
@BlockchainModule
public class SelloController {

    private final SelloService sellos;

    public SelloController(SelloService sellos) {
        this.sellos = sellos;
    }

    @GetMapping
    public List<Sello> listar() {
        return sellos.listar();
    }

    /** 201 con el sello; 503 si la TSA no respondió o no selló bien (no se guarda nada). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Sello sellar() {
        return sellos.sellar().orElseThrow(() -> new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "la autoridad de sellado no respondió o no selló bien; no se guardó nada, intenta más tarde"));
    }

    /** El token DER: `openssl ts -reply -in sello.tsr -text` o `openssl ts -verify` (scripts/sellar_cadena.sh). */
    @GetMapping("/{id}/tsr")
    public ResponseEntity<byte[]> token(@PathVariable long id) {
        byte[] tsr = sellos.respuesta(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "no hay un sello con ese id"));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/timestamp-reply"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"sello-%d.tsr\"".formatted(id))
                .body(tsr);
    }
}
