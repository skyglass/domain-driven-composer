package net.skycomposer.sgc.database.spi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A client's statement as the plugin asks the gateway to decide it (ADR-177): when it arrives, without its bound
 * parameters, and, for a statement the gateway deferred ({@link GatewayAnswer.Deferred}), again when it runs, with its
 * bound parameters (ADR-149); each time with the session's transaction status.
 *
 * @param sql         the statement as the client sent it
 * @param parameters  the text values of its bound parameters, in marker order, {@code null} for SQL {@code NULL};
 *                    empty while it is not bound
 * @param transaction the session's transaction status as the database last reported it
 */
public record ClientStatement(String sql, Optional<List<String>> parameters, Transaction transaction) {

    /** The session's transaction status. */
    public enum Transaction {
        /** outside a transaction block: each statement is a transaction of its own */
        NONE,
        /** in a transaction block */
        OPEN,
        /** in a transaction block that failed and ignores its statements until it ends */
        FAILED
    }

    /** Validates the statement and copies its parameters, which may be {@code null}. */
    public ClientStatement {
        Objects.requireNonNull(sql, "sql must not be null");
        Objects.requireNonNull(parameters, "parameters must not be null");
        Objects.requireNonNull(transaction, "transaction must not be null");
        parameters = parameters.map(values -> Collections.unmodifiableList(new ArrayList<>(values)));
    }

    /**
     * @param sql         the statement as the client sent it
     * @param transaction the session's transaction status
     * @return the statement as it arrives, before it is bound
     */
    public static ClientStatement unbound(final String sql, final Transaction transaction) {
        return new ClientStatement(sql, Optional.empty(), transaction);
    }

    /**
     * @param sql         the statement as the client sent it
     * @param parameters  the text values of its bound parameters, {@code null} for SQL {@code NULL}
     * @param transaction the session's transaction status
     * @return the statement as it runs
     */
    public static ClientStatement bound(final String sql, final List<String> parameters, final Transaction transaction) {
        return new ClientStatement(sql, Optional.of(parameters), transaction);
    }
}
