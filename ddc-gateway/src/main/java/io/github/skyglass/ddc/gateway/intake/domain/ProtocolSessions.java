package io.github.skyglass.ddc.gateway.intake.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import org.jmolecules.ddd.annotation.ValueObject;

import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * The rules of one instance's protocol sessions ({@code dom~protocol-sessions~1}, ADR-181): at most the session limit
 * are open, and a draining instance takes none, ends an idle session at once, and ends a session in a transaction when
 * its transaction ends or at the drain deadline, whichever comes first.
 *
 * @param sessionLimit the most sessions the instance takes
 * @param drainTimeout how long a session in a transaction may still run after the drain starts
 */
@ValueObject
public record ProtocolSessions(int sessionLimit, Duration drainTimeout) {
    /** PostgreSQL's {@code too_many_connections}. */
    public static final String TOO_MANY_CONNECTIONS = "53300";
    /** PostgreSQL's {@code admin_shutdown}, which a client's connection pool answers by connecting again. */
    public static final String ADMIN_SHUTDOWN = "57P01";

    /** Refuses a limit below one and a missing or negative drain timeout. */
    public ProtocolSessions {
        if (sessionLimit < 1) {
            throw new IllegalArgumentException(ErrorMessage.error("E-DDC-43")
                    .message("The protocol session limit {{limit}} is below 1.", sessionLimit)
                    .mitigation("Set ddc.gateway.protocol.max-sessions to 1 or more.").toString());
        }
        Objects.requireNonNull(drainTimeout, "drainTimeout");
        if (drainTimeout.isNegative()) {
            throw new IllegalArgumentException(ErrorMessage.error("E-DDC-44")
                    .message("The protocol drain timeout {{timeout}} is negative.", drainTimeout)
                    .mitigation("Set ddc.gateway.protocol.drain-timeout to 0s or more.").toString());
        }
    }

    /**
     * @param openSessions the sessions open now
     * @param draining     whether the instance drains
     * @return why one more session is refused; empty when it is admitted
     */
    public Optional<Refusal> refusal(final int openSessions, final boolean draining) {
        if (draining) {
            return Optional.of(drainEnd());
        }
        if (openSessions >= this.sessionLimit) {
            return Optional.of(new Refusal(TOO_MANY_CONNECTIONS, ErrorMessage.error("E-DDC-41")
                    .message("This gateway instance already serves its limit of {{limit}} protocol sessions.",
                            this.sessionLimit)
                    .mitigation("Connect again later, run more gateway instances, or raise "
                            + "ddc.gateway.protocol.max-sessions together with the database's max_connections.")
                    .toString()));
        }
        return Optional.empty();
    }

    /**
     * @param drainStart when the drain started
     * @return when a session still in a transaction ends
     */
    public Instant drainDeadline(final Instant drainStart) {
        return drainStart.plus(this.drainTimeout);
    }

    /**
     * @param drainStart when the drain started
     * @param idleSince  since when the session waits for the client's next statement
     * @return when the idle session ends: at the drain's start, or when it became idle during the drain, and never
     *         after the drain deadline
     */
    public Instant endOfIdle(final Instant drainStart, final Instant idleSince) {
        final Instant idle = idleSince.isAfter(drainStart) ? idleSince : drainStart;
        final Instant deadline = drainDeadline(drainStart);
        return idle.isAfter(deadline) ? deadline : idle;
    }

    /** @return the error that ends a session of a draining instance, or refuses a new one */
    public Refusal drainEnd() {
        return new Refusal(ADMIN_SHUTDOWN, ErrorMessage.error("E-DDC-42")
                .message("This gateway instance is shutting down.")
                .mitigation("Reconnect: the new connection goes to a running gateway instance.").toString());
    }
}
