package com.hackcroma.blockchain.application;

import com.hackcroma.blockchain.BlockchainModule;
import com.hackcroma.blockchain.domain.Block;
import com.hackcroma.blockchain.domain.BlockRepository;
import com.hackcroma.blockchain.domain.ChainHasher;
import com.hackcroma.blockchain.domain.ChainVerifier;
import com.hackcroma.blockchain.domain.Verification;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Caso de uso: agregar un bloque al final de la cadena y verificarla. */
@Service
@BlockchainModule
public class LedgerService {

    private final BlockRepository blocks;

    public LedgerService(BlockRepository blocks) {
        this.blocks = blocks;
    }

    public List<Block> chain() {
        return blocks.findChain();
    }

    /**
     * Sella dentro de la transacción de quien llama: si la operación de dinero se
     * revierte, su bloque también. El candado vive en la base y dura hasta el
     * commit, así dos operaciones simultáneas no bifurcan la cadena.
     */
    @Transactional
    public Block append(String content) {
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("el contenido del bloque no puede estar vacío");
        }
        blocks.lockChain();
        String prev = blocks.findLast().map(Block::hash).orElse(ChainHasher.GENESIS);

        // Truncado a microsegundos porque es lo que guarda TIMESTAMPTZ: si se
        // sella con nanos, lo que vuelve de la DB ya no da el mismo hash y la
        // verificación falla siempre.
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Block sealed = new Block(null, content, now, prev, ChainHasher.hash(prev, content, now));
        return blocks.save(sealed);
    }

    public Verification verify() {
        return ChainVerifier.verify(blocks.findChain());
    }
}
