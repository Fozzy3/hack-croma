package com.hackcroma.blockchain.application;

import com.hackcroma.blockchain.BlockchainModule;
import com.hackcroma.blockchain.domain.Block;
import com.hackcroma.blockchain.domain.BlockRepository;
import com.hackcroma.blockchain.domain.ChainHasher;
import com.hackcroma.blockchain.domain.ChainVerifier;
import com.hackcroma.blockchain.domain.EstadoActual;
import com.hackcroma.blockchain.domain.Verification;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import com.hackcroma.blockchain.domain.BloqueSellado;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Caso de uso: agregar un bloque al final de la cadena y verificarla. */
@Service
@BlockchainModule
public class LedgerService {

    private final BlockRepository blocks;
    private final ObjectProvider<EstadoActual> estado;
    private final ApplicationEventPublisher eventos;

    public LedgerService(BlockRepository blocks, ObjectProvider<EstadoActual> estado, ApplicationEventPublisher eventos) {
        this.blocks = blocks;
        this.estado = estado;
        this.eventos = eventos;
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
        Block guardado = blocks.save(sealed);
        // Único punto por donde pasa toda escritura: de aquí sale el aviso en vivo (/vivo), que se envía solo
        // después del commit. Un rollback (un simulacro, un error) no avisa nada.
        eventos.publishEvent(new BloqueSellado(guardado.id(), content));
        return guardado;
    }

    /** Una sola foto de la base: si no, un movimiento a mitad de la lectura parecería una adulteración. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Verification verify() {
        List<Block> chain = blocks.findChain();
        Verification cadena = ChainVerifier.verify(chain);
        EstadoActual actual = estado.getIfAvailable();
        if (!cadena.valid() || actual == null) {
            return cadena;
        }
        String esperada = chain.isEmpty() ? EstadoActual.VACIO : EstadoActual.de(chain.getLast());
        return esperada == null || esperada.equals(actual.huella()) ? cadena
                : new Verification(false, chain.size(), chain.isEmpty() ? null : chain.getLast().id());
    }
}
