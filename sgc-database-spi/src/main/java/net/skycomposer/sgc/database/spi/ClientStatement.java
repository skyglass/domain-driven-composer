package net.skycomposer.sgc.database.spi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A client's statement as the plugin asks the gateway to decide it (ADR-177): when it arrives, without its bound
 * parameters, and, for a statement the gateway deferred ({@link GatewayAnswer.Deferred}), again when it runs, with its
 * bound parameters and the session's transaction status (ADR-149).
 *
 * @param sql           the statement as the client sent it
 * @param parameters    the text values of its bound parameters, in marker order, {@code null} for SQL {@code NULL};
 *                      empty while it is not bound
 * @param inTransaction whether the session is in a transaction block when it runs; {@code false} while it is not bound
 */
public record ClientStatement(String sql, Optional<List<String>> parameters, boolean inTransaction) {

    /** Validates the statement and copies its parameters, which may be {@code null}. */
    public ClientStatement {
        Objects.requireNonNull(sql, "sql must not be null");
        Objects.requireNonNull(parameters, "parameters must not be null");
        parameters = parameters.map(values -> Collections.unmodifiableList(new ArrayList<>(values)));
    }

    /**
     * @param sql the statement as the client sent it
     * @return the statement as it arrives, before it is bound
     */
    public static ClientStatement unbound(final String sql) {
        return new ClientStatement(sql, Optional.empty(), false);
    }

    /**
     * @param sql           the statement as the client sent it
     * @param parameters    the text values of its bound parameters, {@code null} for SQL {@code NULL}
     * @param inTransaction whether the session is in a transaction block
     * @return the statement as it runs
     */
    public static ClientStatement bound(final String sql, final List<String> parameters, final boolean inTransaction) {
        return new ClientStatement(sql, Optional.of(parameters), inTransaction);
    }
}
