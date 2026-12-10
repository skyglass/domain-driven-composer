package io.github.skyglass.ddc.database.spi;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * The gateway's lease of one protocol session (ADR-181): the plugin takes it before it connects to the database,
 * refuses the session when the lease is refused, tells it whether the session is in a transaction, ends the session
 * when the lease ends it, and closes it when the session ends.
 */
public interface SessionLease extends AutoCloseable {
    /** @return why the gateway takes no more sessions, as the client sees a database's error; empty when leased */
    Optional<GatewayAnswer.Refused> refusal();

    /** @return completes with the error to end the session with, such as when its instance drains */
    CompletableFuture<GatewayAnswer.Refused> end();

    /**
     * @param inTransaction whether the session is in a transaction or runs a statement, rather than waiting for the
     *                      client's next one
     */
    void inTransaction(boolean inTransaction);

    /** Gives the session back when it ended. */
    @Override
    void close();

    /** @return a lease that is never refused and never ends the session, for a gateway that bounds no sessions */
    static SessionLease unbounded() {
        return new SessionLease() {
            private final CompletableFuture<GatewayAnswer.Refused> never = new CompletableFuture<>();

            @Override
            public Optional<GatewayAnswer.Refused> refusal() {
                return Optional.empty();
            }

            @Override
            public CompletableFuture<GatewayAnswer.Refused> end() {
                return this.never;
            }

            @Override
            public void inTransaction(final boolean inTransaction) {
                // nothing to bound
            }

            @Override
            public void close() {
                // nothing to give back
            }
        };
    }
}
