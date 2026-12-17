package net.skycomposer.sgc.gateway.intake.domain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.jmolecules.ddd.annotation.ValueObject;

import net.skycomposer.sgc.database.spi.StatementKind;
import net.skycomposer.sgc.errors.ErrorMessage;

/**
 * What a client session keeps of its asynchronous transactions whose apply it has not seen yet: for each schema of a
 * reference, the write-log position of its last one ({@code dom~own-asynchronous-writes~1}, ADR-180). A read or a
 * synchronous statement waits for the schemas it names, so the session reads its own writes and keeps its order.
 *
 * @param positions the last unapplied position of each schema's log
 */
@ValueObject
public record OwnAsynchronousWrites(Map<Awaited.Log, Long> positions) {
    /** SQLSTATE {@code object_not_in_prerequisite_state}: the session's asynchronous writes are not applied yet. */
    public static final String NOT_APPLIED = "55000";

    /** Copies the positions. */
    public OwnAsynchronousWrites {
        positions = Map.copyOf(positions);
    }

    /** @return a session without unapplied asynchronous writes */
    public static OwnAsynchronousWrites none() {
        return new OwnAsynchronousWrites(Map.of());
    }

    /**
     * A schema's log up to a position the session waits for.
     *
     * @param log      the schema's log
     * @param position the position of the session's last asynchronous write into it
     */
    public record Awaited(Log log, long position) {
        /** Validates the wait. */
        public Awaited {
            Objects.requireNonNull(log, "log must not be null");
        }

        /**
         * A schema's write log.
         *
         * @param reference the schema's reference
         * @param schema    the schema
         */
        public record Log(String reference, String schema) {
            /** Validates the log. */
            public Log {
                Objects.requireNonNull(reference, "reference must not be null");
                Objects.requireNonNull(schema, "schema must not be null");
            }
        }
    }

    /**
     * @param written an asynchronous transaction of the session, now in its schema's write log
     * @return the session's writes with it; an earlier position than the kept one changes nothing
     */
    public OwnAsynchronousWrites committed(final Awaited written) {
        final Map<Awaited.Log, Long> next = new HashMap<>(this.positions);
        next.merge(written.log(), written.position(), Math::max);
        return new OwnAsynchronousWrites(next);
    }

    /**
     * @param reference the reference the statement runs on
     * @param schemas   the schemas the statement names
     * @return what the statement waits for: the last write of each schema it names, nothing for another schema
     */
    public List<Awaited> awaitedBy(final String reference, final Collection<String> schemas) {
        final List<Awaited> awaited = new ArrayList<>();
        for (final String schema : schemas) {
            final Awaited.Log log = new Awaited.Log(reference, schema);
            final Long position = this.positions.get(log);
            if (position != null) {
                awaited.add(new Awaited(log, position));
            }
        }
        return List.copyOf(awaited);
    }

    /**
     * @param applied a schema's log as far as the session saw it applied
     * @return the session's writes without the schema once its applied position reached the session's last write
     */
    public OwnAsynchronousWrites applied(final Awaited applied) {
        final Long position = this.positions.get(applied.log());
        if (position == null || position > applied.position()) {
            return this;
        }
        final Map<Awaited.Log, Long> next = new HashMap<>(this.positions);
        next.remove(applied.log());
        return new OwnAsynchronousWrites(next);
    }

    /**
     * Answers a statement whose wait for the session's own writes ended at the timeout, by its kind.
     *
     * @param kind the statement's kind
     * @param late what it still waited for
     * @return the warning a read runs with, or the refusal of any other statement, which never runs before them
     */
    public static LateAnswer late(final StatementKind kind, final List<Awaited> late) {
        final String schemas = String.join(", ", late.stream().map(each -> each.log().schema()).toList());
        if (kind == StatementKind.READ) {
            return new LateAnswer(Optional.of(ErrorMessage.warning("W-SGC-120")
                    .message("The session's asynchronous writes into {{schemas}} are not applied yet, so this read "
                            + "may not see them.", schemas)
                    .mitigation("Read again later, or write synchronously (/* sgc: sync */) when the session reads "
                            + "its writes at once.")
                    .toString()), Optional.empty());
        }
        return new LateAnswer(Optional.empty(), Optional.of(new Refusal(NOT_APPLIED, ErrorMessage.error("E-SGC-121")
                .message("The session's asynchronous writes into {{schemas}} are not applied yet, and a synchronous "
                        + "statement never runs before them.", schemas)
                .mitigation("Retry the statement once the writes are applied; if it keeps failing, ask the operator "
                        + "to check the apply of the schema.")
                .toString())));
    }

    /**
     * The answer to a statement that waited too long for the session's own writes.
     *
     * @param warning the warning a read runs with
     * @param refusal the refusal of any other statement
     */
    public record LateAnswer(Optional<String> warning, Optional<Refusal> refusal) {
        /** Validates the answer. */
        public LateAnswer {
            Objects.requireNonNull(warning, "warning must not be null");
            Objects.requireNonNull(refusal, "refusal must not be null");
        }
    }
}
