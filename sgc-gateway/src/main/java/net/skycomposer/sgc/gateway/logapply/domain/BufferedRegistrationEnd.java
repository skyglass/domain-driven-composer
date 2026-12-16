package net.skycomposer.sgc.gateway.logapply.domain;

import java.util.Objects;
import java.util.Optional;

import org.jmolecules.ddd.annotation.ValueObject;

import net.skycomposer.sgc.errors.ErrorMessage;

/**
 * The end of a buffered schema's registration (`dom~buffered-registration-end~1`): it ends only when the apply login
 * can no longer use the schema and its applied position has reached its log's last position, so nothing unapplied is
 * left behind.
 *
 * @param reference the schema's reference
 * @param schema    the buffered schema
 */
@ValueObject
public record BufferedRegistrationEnd(String reference, String schema) {

    /** Validates the end. */
    public BufferedRegistrationEnd {
        Objects.requireNonNull(reference, "reference must not be null");
        Objects.requireNonNull(schema, "schema must not be null");
    }

    /**
     * @param reference the schema's reference
     * @param schema    the buffered schema
     * @param usable    whether the apply login may still use the schema
     * @param applied   the schema's applied position
     * @param last      its log's last position
     * @return the end of its registration; empty while it stays
     */
    // [impl -> dsn~buffered-asynchronous-writes~1]
    public static Optional<BufferedRegistrationEnd> decide(final String reference, final String schema,
            final boolean usable, final long applied, final long last) {
        return usable || applied < last ? Optional.empty() : Optional.of(new BufferedRegistrationEnd(reference, schema));
    }

    /** @return the warning an operator reads */
    public String warning() {
        return ErrorMessage.warning("W-SGC-119")
                .message("The registration of the buffered schema {{schema}} of reference {{reference}} ended, because "
                        + "the apply login can no longer use the schema and its write log is applied.", this.schema,
                        this.reference)
                .mitigation("To buffer it again, have the DBA create the schema and grant the apply login its writes; "
                        + "the next asynchronous write registers it. Its earlier dead letters stay in the apply "
                        + "schema's table dead_letter.")
                .toString();
    }
}
