package net.skycomposer.sgc.gateway.writeintake.domain;

import java.util.Optional;

import org.jmolecules.ddd.annotation.Service;

import net.skycomposer.sgc.database.spi.StatementAnalysis;
import net.skycomposer.sgc.errors.ErrorMessage;

/**
 * Decides whether intake can take a write asynchronously by its form: a write whose answer is its row count alone, which
 * the apply runs later as it was sent (`dom~asynchronous-write-acceptance~1`).
 */
@Service
public class AsynchronousWriteAcceptanceDomainService {
    static final String NOT_ASYNCHRONOUS = "not-asynchronous";
    static final String BACKLOG = "backlog";
    private static final String FEATURE_NOT_SUPPORTED = "0A000";
    private static final String CONFIGURATION_LIMIT_EXCEEDED = "53400";

    /**
     * @param analysis the write's analysis
     * @return the refusal of a statement that is not one `INSERT` of a `VALUES` list, `UPDATE`, `DELETE`, or
     *         `MERGE` without `RETURNING`; empty when it may be taken asynchronously
     */
    // [impl -> dsn~buffered-asynchronous-writes~1]
    public Optional<IntakeRefusal> refusal(final StatementAnalysis analysis) {
        if (analysis.plainWrite()) {
            return Optional.empty();
        }
        return Optional.of(new IntakeRefusal(NOT_ASYNCHRONOUS, "", FEATURE_NOT_SUPPORTED, ErrorMessage.error("E-SGC-93")
                .message("The statement cannot be taken asynchronously: only one INSERT of a VALUES list, UPDATE, "
                        + "DELETE, or MERGE without RETURNING can.")
                .mitigation("Send it synchronously, without the marker /* sgc: async */ or the setting "
                        + "sgc.write_mode = 'async'.")
                .toString()));
    }

    /**
     * @param schema     the schema the transaction writes
     * @param backlog    the schema's committed transactions that are not applied yet
     * @param maxBacklog the setting {@code sgc.gateway.buffer.max-backlog}
     * @return the retryable refusal of a new asynchronous transaction while the backlog is full; empty below it
     */
    // [impl -> dsn~buffered-asynchronous-writes~1]
    public Optional<IntakeRefusal> backlogRefusal(final String schema, final long backlog, final long maxBacklog) {
        if (backlog < maxBacklog) {
            return Optional.empty();
        }
        return Optional.of(new IntakeRefusal(BACKLOG, schema, CONFIGURATION_LIMIT_EXCEEDED, ErrorMessage
                .error("E-SGC-95")
                .message("The write log of the schema {{schema}} holds {{backlog}} transactions the gateway has not "
                        + "applied yet, as many as sgc.gateway.buffer.max-backlog allows.", schema,
                        String.valueOf(backlog))
                .mitigation("Retry the transaction later, once the gateway applied the backlog; if it stays full, ask "
                        + "the operator to check the apply (sgc.buffer.apply.*) or to raise the setting.")
                .toString()));
    }
}
