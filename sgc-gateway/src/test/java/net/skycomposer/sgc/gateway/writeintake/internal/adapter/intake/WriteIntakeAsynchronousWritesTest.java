package net.skycomposer.sgc.gateway.writeintake.internal.adapter.intake;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.database.spi.GatewayAnswer;
import net.skycomposer.sgc.database.spi.SessionSearchPath;
import net.skycomposer.sgc.gateway.AsynchronousWrites;
import net.skycomposer.sgc.gateway.writeintake.application.port.BufferedWriteLog;
import net.skycomposer.sgc.gateway.writeintake.application.service.AsynchronousWriteAcceptorUseCase;
import net.skycomposer.sgc.gateway.writeintake.domain.AsynchronousTransaction;
import net.skycomposer.sgc.gateway.writeintake.domain.BufferAcceptance;

class WriteIntakeAsynchronousWritesTest {
    private static final String SQL = "/* sgc: async key='pay-4711' */ INSERT INTO transfer (id) VALUES ($1)";
    private static final AsynchronousWrites.AsynchronousTransaction WRITE = new AsynchronousWrites.AsynchronousTransaction(
            "rewind-bank", "transfers", List.of(new AsynchronousWrites.Write(SQL, List.of("7"))),
            Optional.of("pay-4711"), new SessionSearchPath("transfers", List.of("transfers", "public")));

    private static GatewayAnswer append(final BufferedWriteLog log,
            final AsynchronousWrites.AsynchronousTransaction write) {
        final AsynchronousWriteAcceptorUseCase acceptor = mock(AsynchronousWriteAcceptorUseCase.class);
        when(acceptor.accept(any())).thenAnswer(call -> log.append(call.getArgument(0)));
        return new WriteIntakeAsynchronousWrites(acceptor).append(write).answer();
    }

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void answersAWriteInTheLogWithZeroRowsAndItsTransactionId() {
        final AsynchronousTransaction[] logged = new AsynchronousTransaction[1];
        final GatewayAnswer answer = append(transaction -> {
            logged[0] = transaction;
            return CompletableFuture.completedFuture(new BufferAcceptance("tx-1", false));
        }, WRITE);
        assertThat(answer).isInstanceOfSatisfying(GatewayAnswer.Accepted.class, accepted -> {
            assertThat(accepted.commandTag()).isEqualTo("INSERT 0 0");
            assertThat(accepted.warning()).startsWith("W-SGC-96:").contains("'tx-1'", "'transfers'", "applies it");
        });
        assertThat(logged[0]).isEqualTo(new AsynchronousTransaction("rewind-bank", "transfers",
                List.of(new AsynchronousTransaction.Write(SQL, List.of("7"))), Optional.of("pay-4711"),
                "\"transfers\", \"public\"", ""));
    }

    @Test
    void answersAResendWithTheFirstTransactionId() {
        assertThat(append(transaction -> CompletableFuture.completedFuture(new BufferAcceptance("tx-1", true)), WRITE))
                .isInstanceOfSatisfying(GatewayAnswer.Accepted.class,
                        accepted -> assertThat(accepted.warning()).contains("'tx-1'", "resend", "adds nothing"));
    }

    @Test
    void refusesAWriteTheLogDidNotTake() {
        assertThat(append(transaction -> CompletableFuture.failedFuture(new IllegalStateException("E-SGC-105: lost")),
                WRITE)).isEqualTo(new GatewayAnswer.Refused("58000", "E-SGC-105: lost"));
        assertThat(append(transaction -> CompletableFuture.failedFuture(new IllegalArgumentException("E-SGC-106: big")),
                WRITE)).isEqualTo(new GatewayAnswer.Refused("54000", "E-SGC-106: big"));
    }

    @Test
    void namesTheCommandOfEachFormWithZeroRows() {
        assertThat(AsynchronousWrites.commandTag("/* sgc: async */ insert into t values (1)"))
                .isEqualTo("INSERT 0 0");
        assertThat(AsynchronousWrites.commandTag("/* sgc: async */\n UPDATE t SET a = 1")).isEqualTo("UPDATE 0");
        assertThat(AsynchronousWrites.commandTag("DELETE FROM t")).isEqualTo("DELETE 0");
        assertThat(AsynchronousWrites.commandTag("/* a */ /* sgc: async */ MERGE INTO t USING s ON true"))
                .isEqualTo("MERGE 0");
    }
}
