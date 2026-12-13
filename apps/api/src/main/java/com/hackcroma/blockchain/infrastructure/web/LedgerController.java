package com.hackcroma.blockchain.infrastructure.web;

import com.hackcroma.blockchain.BlockchainModule;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.blockchain.domain.Block;
import com.hackcroma.blockchain.domain.Verification;
import com.hackcroma.shared.Identidad;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Solo lectura: los bloques los sella el sistema al mover dinero o cambiar topes.
 * Nadie escribe en la auditoría por HTTP.
 */
@RestController
@RequestMapping("/ledger")
@BlockchainModule
public class LedgerController {

    private final LedgerService ledger;

    public LedgerController(LedgerService ledger) {
        this.ledger = ledger;
    }

    @GetMapping
    public List<Block> chain() {
        return ledger.chain().stream()
                .map(b -> new Block(b.id(), Identidad.tapar(b.content()), b.createdAt(), b.prevHash(), b.hash())).toList();
    }

    @GetMapping("/verify")
    public Verification verify() {
        return ledger.verify();
    }
}
