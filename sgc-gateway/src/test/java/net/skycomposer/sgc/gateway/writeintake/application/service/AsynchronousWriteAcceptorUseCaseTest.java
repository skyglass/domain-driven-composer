package net.skycomposer.sgc.gateway.writeintake.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.gateway.writeintake.application.port.BufferBacklogs;
import net.skycomposer.sgc.gateway.writeintake.application.port.BufferedWriteLog;
import net.skycomposer.sgc.gateway.writeintake.domain.AsynchronousTransaction;
import net.skycomposer.sgc.gateway.writeintake.domain.BufferAcceptance;
import net.skycomposer.sgc.gateway.writeintake.domain.Bufferability;
import net.skycomposer.sgc.gateway.writeintake.domain.KnownTransaction;
import net.skycomposer.sgc.gateway.writeintake.domain.RecordedOutcome;

class AsynchronousWriteAcceptorUseCaseTest {
    private static final BufferBacklogs NO_BACKLOG = (reference, schema) -> 0;
    private static final BufferedWriteLog NO_LOG = appending(transaction -> CompletableFuture
            .failedFuture(new IllegalStateException("no write log")));

    private static BufferedWriteLog appending(
            final Function<AsynchronousTransaction, CompletableFuture<BufferAcceptance>> append) {
        return new BufferedWriteLog() {
            @Override
            public CompletableFuture<BufferAcceptance> append(final AsynchronousTransaction transaction) {
                return append.apply(transaction);
            }

            @Override
            public CompletableFuture<Void> appliedUpTo(final String reference, final String schema,
                    final long position) {
                return CompletableFuture.completedFuture(null);
            }

            @Override
            public List<KnownTransaction> known(final String reference, final String asked) {
                return List.of();
            }

            @Override
            public long appliedPosition(final String reference, final String schema) {
                return 0;
            }

            @Override
            public Optional<RecordedOutcome> outcome(final String reference, final String schema,
                    final long position) {
                return Optional.empty();
            }
        };
    }

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void anAcceptedTransactionIsAppendedToTheWriteLog() {
        final AsynchronousTransaction transaction = new AsynchronousTransaction("rewind-bank", "transfers",
                List.of(new AsynchronousTransaction.Write("INSERT INTO transfers.transfer VALUES (7)")),
                Optional.empty(), "\"transfers\"", "");
        assertThat(new AsynchronousWriteAcceptorUseCase((reference, schema) -> Bufferability.BUFFERABLE,
                appending(appended -> CompletableFuture.completedFuture(
                        new BufferAcceptance("tx-" + appended.schema(), false))),
                NO_BACKLOG, 10)
                .accept(transaction).join()).isEqualTo(new BufferAcceptance("tx-transfers", false));
    }

    @Test
    void aBufferableSchemaMayBeRegistered() {
        assertThat(new AsynchronousWriteAcceptorUseCase((reference, schema) -> Bufferability.BUFFERABLE, NO_LOG, NO_BACKLOG, 10)
                .registrationRefusal("rewind-bank", "transfers")).isEmpty();
    }

    @Test
    void aSchemaThatIsMissingOrNotGrantedIsRefusedLikeAMissingPrivilege() {
        assertThat(new AsynchronousWriteAcceptorUseCase((reference, schema) -> Bufferability.NOT_BUFFERABLE, NO_LOG, NO_BACKLOG, 10)
                .registrationRefusal("rewind-bank", "archive")).hasValueSatisfying(refusal -> {
                    assertThat(refusal.sqlState()).isEqualTo("42501");
                    assertThat(refusal.message()).startsWith("E-SGC-98").contains("archive", "apply login");
                });
    }

    @Test
    void aCatalogThatCannotAnswerAsksForARetry() {
        assertThat(new AsynchronousWriteAcceptorUseCase((reference, schema) -> Bufferability.UNKNOWN, NO_LOG, NO_BACKLOG, 10)
                .registrationRefusal("rewind-bank", "archive")).hasValueSatisfying(refusal -> {
                    assertThat(refusal.sqlState()).isEqualTo("57P03");
                    assertThat(refusal.message()).startsWith("E-SGC-100").contains("Retry");
                });
    }

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void aNewTransactionIsRefusedRetryablyWhileItsSchemasBacklogIsFull() {
        final AsynchronousWriteAcceptorUseCase acceptor = new AsynchronousWriteAcceptorUseCase(
                (reference, schema) -> Bufferability.BUFFERABLE, NO_LOG,
                (reference, schema) -> "transfers".equals(schema) ? 10 : 9, 10);
        assertThat(acceptor.backlogRefusal("rewind-bank", "accounts")).isEmpty();
        assertThat(acceptor.backlogRefusal("rewind-bank", "transfers")).hasValueSatisfying(refusal -> {
            assertThat(refusal.sqlState()).isEqualTo("53400");
            assertThat(refusal.message()).startsWith("E-SGC-95").contains("transfers", "10", "Retry");
        });
    }
}
