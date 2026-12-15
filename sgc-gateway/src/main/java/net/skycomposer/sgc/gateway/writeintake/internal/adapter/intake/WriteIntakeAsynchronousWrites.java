package net.skycomposer.sgc.gateway.writeintake.internal.adapter.intake;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletionException;
import java.util.stream.Collectors;

import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.stereotype.Component;

import net.skycomposer.sgc.database.spi.GatewayAnswer;
import net.skycomposer.sgc.errors.ErrorMessage;
import net.skycomposer.sgc.gateway.AsynchronousWrites;
import net.skycomposer.sgc.gateway.writeintake.application.service.AsynchronousWriteAcceptorUseCase;
import net.skycomposer.sgc.gateway.writeintake.domain.BufferAcceptance;
import net.skycomposer.sgc.gateway.writeintake.domain.IntakeRefusal;

/**
 * Serves the statement intake's asynchronous writes with the write intake's acceptor (ADR-149): each write is one
 * transaction, and its answer reports 0 rows and the warning {@code W-SGC-96} with the transaction's ID, because its
 * rows are known only at apply.
 */
@PrimaryAdapter
@Component
class WriteIntakeAsynchronousWrites implements AsynchronousWrites {
    private static final String SYSTEM_ERROR = "58000";
    private static final String LIMIT_EXCEEDED = "54000";

    private final AsynchronousWriteAcceptorUseCase acceptor;

    WriteIntakeAsynchronousWrites(final AsynchronousWriteAcceptorUseCase acceptor) {
        this.acceptor = acceptor;
    }

    // [impl -> dsn~buffered-asynchronous-writes~1]
    @Override
    public Appended append(final AsynchronousTransaction write) {
        final Optional<IntakeRefusal> full = this.acceptor.backlogRefusal(write.reference(), write.schema());
        if (full.isPresent()) {
            return Appended.refused(new GatewayAnswer.Refused(full.get().sqlState(), full.get().message()));
        }
        final net.skycomposer.sgc.gateway.writeintake.domain.AsynchronousTransaction transaction =
                new net.skycomposer.sgc.gateway.writeintake.domain.AsynchronousTransaction(write.reference(),
                        write.schema(), write.writes().stream().map(each -> new net.skycomposer.sgc.gateway.writeintake
                                .domain.AsynchronousTransaction.Write(each.sql(), each.parameters())).toList(),
                write.idempotencyKey(), searchPath(write.searchPath().schemas()), "");
        final BufferAcceptance accepted;
        try {
            accepted = this.acceptor.accept(transaction).join();
        } catch (final CompletionException | CancellationException failed) {
            final Throwable cause = failed.getCause() == null ? failed : failed.getCause();
            return Appended.refused(new GatewayAnswer.Refused(cause instanceof IllegalArgumentException ? LIMIT_EXCEEDED
                    : SYSTEM_ERROR, String.valueOf(cause.getMessage())));
        }
        return new Appended(new GatewayAnswer.Accepted(AsynchronousWrites.commandTag(write.writes().getFirst().sql()),
                warning(accepted, write.schema())), Optional.of(accepted.transactionId()));
    }

    private static String warning(final BufferAcceptance accepted, final String schema) {
        return ErrorMessage.warning("W-SGC-96")
                .message(accepted.resend()
                        ? "The transaction {{id}} was in the write log of the schema {{schema}} already: this resend "
                                + "of its idempotency key adds nothing, and the gateway applies it once."
                        : "The transaction {{id}} is in the write log of the schema {{schema}}: the gateway applies it "
                                + "to the database later, and its rows are not counted.",
                        accepted.transactionId(), schema)
                .mitigation("Write synchronously (/* sgc: sync */) when the client needs the row count or reads the "
                        + "rows at once.")
                .toString();
    }

    private static String searchPath(final List<String> schemas) {
        return schemas.stream().map(schema -> "\"" + schema.replace("\"", "\"\"") + "\"")
                .collect(Collectors.joining(", "));
    }
}
