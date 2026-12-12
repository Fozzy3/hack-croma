package com.hackcroma.blockchain.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hackcroma.blockchain.domain.Block;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sellar ocurre dentro de la transacción de la operación de dinero. Si el candado
 * se suelta antes del commit, dos operaciones leen el mismo último bloque y la
 * cadena se bifurca. Sin @Transactional: hacen falta dos transacciones reales.
 */
@SpringBootTest
class LedgerConcurrencyTest {

    @Autowired
    private LedgerService ledger;

    @Autowired
    private PlatformTransactionManager transacciones;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void laSegundaTransaccionEsperaElCommitDeLaPrimera() throws Exception {
        TransactionTemplate tx = new TransactionTemplate(transacciones);
        Block[] primero = new Block[1];
        CompletableFuture<?>[] segundo = new CompletableFuture<?>[1];

        try {
            tx.executeWithoutResult(estado -> {
                primero[0] = ledger.append("primera operación");
                segundo[0] = CompletableFuture.supplyAsync(
                        () -> tx.execute(otro -> ledger.append("segunda operación")));
                assertThatThrownBy(() -> segundo[0].get(500, TimeUnit.MILLISECONDS))
                        .isInstanceOf(TimeoutException.class);
            });

            Block siguiente = (Block) segundo[0].get(5, TimeUnit.SECONDS);
            assertThat(siguiente.prevHash()).isEqualTo(primero[0].hash());
        } finally {
            if (segundo[0] != null) {
                segundo[0].handle((ok, error) -> null).get(5, TimeUnit.SECONDS);
            }
            jdbc.update("DELETE FROM ledger_entries WHERE content IN ('primera operación', 'segunda operación')");
        }
    }
}
