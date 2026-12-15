package net.skycomposer.sgc.gateway.writeintake.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.gateway.writeintake.application.port.BufferedWriteLog;
import net.skycomposer.sgc.gateway.writeintake.domain.AsynchronousTransaction;
import net.skycomposer.sgc.gateway.writeintake.domain.BufferAcceptance;
import net.skycomposer.sgc.gateway.writeintake.domain.Bufferability;

class AsynchronousWriteAcceptorUseCaseTest {
    private static final BufferedWriteLog NO_LOG = transaction -> CompletableFuture
            .failedFuture(new IllegalStateException("no write log"));

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void anAcceptedTransactionIsAppendedToTheWriteLog() {
        final AsynchronousTransaction transaction = new AsynchronousTransaction("rewind-bank", "transfers",
                List.of(new AsynchronousTransaction.Write("INSERT INTO transfers.transfer VALUES (7)")),
                Optional.empty(), "\"transfers\"", "");
        assertThat(new AsynchronousWriteAcceptorUseCase((reference, schema) -> Bufferability.BUFFERABLE,
                appended -> CompletableFuture.completedFuture(new BufferAcceptance("tx-" + appended.schema(), false)))
                .accept(transaction).join()).isEqualTo(new BufferAcceptance("tx-transfers", false));
    }

    @Test
    void aBufferableSchemaMayBeRegistered() {
        assertThat(new AsynchronousWriteAcceptorUseCase((reference, schema) -> Bufferability.BUFFERABLE, NO_LOG)
                .registrationRefusal("rewind-bank", "transfers")).isEmpty();
    }

    @Test
    void aSchemaThatIsMissingOrNotGrantedIsRefusedLikeAMissingPrivilege() {
        assertThat(new AsynchronousWriteAcceptorUseCase((reference, schema) -> Bufferability.NOT_BUFFERABLE, NO_LOG)
                .registrationRefusal("rewind-bank", "archive")).hasValueSatisfying(refusal -> {
                    assertThat(refusal.sqlState()).isEqualTo("42501");
                    assertThat(refusal.message()).startsWith("E-SGC-98").contains("archive", "apply login");
                });
    }

    @Test
    void aCatalogThatCannotAnswerAsksForARetry() {
        assertThat(new AsynchronousWriteAcceptorUseCase((reference, schema) -> Bufferability.UNKNOWN, NO_LOG)
                .registrationRefusal("rewind-bank", "archive")).hasValueSatisfying(refusal -> {
                    assertThat(refusal.sqlState()).isEqualTo("57P03");
                    assertThat(refusal.message()).startsWith("E-SGC-100").contains("Retry");
                });
    }
}
