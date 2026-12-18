package net.skycomposer.sgc.gateway.writeintake.domain;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NavigableSet;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;

import org.jmolecules.ddd.annotation.Service;

import net.skycomposer.sgc.errors.ErrorMessage;

/**
 * The producer sessions of the buffered write log, as the instance group commits them ({@code dom~producer-sessions~1}):
 * for each role, producer, and schema, the highest epoch and the last sequence number the log took, and the positions of
 * its transactions not applied yet. It decides each write in commit order, so every instance decides alike; it is not
 * thread-safe, and its owner decides under one lock.
 */
@Service
public final class ProducerSessions {
    /** The SQLSTATE of a sequence number already taken under another key. */
    public static final String TAKEN = "22023";
    /** The SQLSTATE of a gap and of a fenced epoch, which the producer may retry. */
    public static final String OUT_OF_ORDER = "55000";
    /** The SQLSTATE of a write beyond the in-flight limit, which the producer may retry. */
    public static final String TOO_MANY_IN_FLIGHT = "53400";

    /** How many producer sessions the log keeps; beyond it, the oldest one with nothing in flight is forgotten. */
    public static final int MAX_SESSIONS = 100_000;

    private final int maxInFlight;
    private final int maxSessions;
    private final LinkedHashMap<Id, Session> sessions = new LinkedHashMap<>();

    /**
     * A producer session's identity.
     *
     * @param role      the role that writes
     * @param producer  the producer's name
     * @param reference the schema's reference
     * @param schema    the schema
     */
    public record Id(String role, String producer, String reference, String schema) {
        /** Validates the identity. */
        public Id {
            Objects.requireNonNull(role, "role must not be null");
            Objects.requireNonNull(producer, "producer must not be null");
            Objects.requireNonNull(reference, "reference must not be null");
            Objects.requireNonNull(schema, "schema must not be null");
        }
    }

    /**
     * One producer session.
     *
     * @param epoch    its highest epoch
     * @param sequence the last sequence number it took in that epoch
     * @param inFlight the positions of its transactions not applied yet
     */
    public record Session(long epoch, long sequence, NavigableSet<Long> inFlight) {
        /** Copies the positions. */
        public Session {
            inFlight = new TreeSet<>(inFlight);
        }
    }

    /** @param maxInFlight how many transactions of a producer session may be accepted and not yet applied */
    public ProducerSessions(final int maxInFlight) {
        this(maxInFlight, MAX_SESSIONS);
    }

    /**
     * @param maxInFlight how many transactions of a producer session may be accepted and not yet applied
     * @param maxSessions how many producer sessions are kept
     */
    public ProducerSessions(final int maxInFlight, final int maxSessions) {
        if (maxInFlight < 1 || maxSessions < 1) {
            throw new IllegalArgumentException("A producer may have at least one transaction in flight, and the log "
                    + "keeps at least one producer session.");
        }
        this.maxInFlight = maxInFlight;
        this.maxSessions = maxSessions;
    }

    /**
     * Decides a write that is no resend of a remembered key; a refused write changes nothing.
     *
     * @param id   the producer session
     * @param mark the write's producer mark
     * @return empty when the write may take the next position, else the refusal
     */
    // [impl -> dsn~buffered-asynchronous-writes~1]
    public Optional<IntakeRefusal> refusal(final Id id, final ProducerMark mark) {
        final Session session = this.sessions.get(id);
        final long epoch = session == null ? 0 : session.epoch();
        if (mark.epoch() < epoch) {
            return Optional.of(new IntakeRefusal("producer-epoch", id.producer(), OUT_OF_ORDER, ErrorMessage
                    .error("E-SGC-137")
                    .message("The epoch {{epoch}} of the producer {{producer}} in the schema {{schema}} is fenced by "
                            + "its epoch {{newer}}.", mark.epoch(), id.producer(), id.schema(), epoch)
                    .mitigation("Stop this instance of the producer: a newer one took over. A producer that starts "
                            + "again sends a higher epoch and its sequence from 1.")
                    .toString()));
        }
        final long expected = session == null || mark.epoch() > epoch ? 1 : session.sequence() + 1;
        if (mark.sequence() < expected) {
            return Optional.of(outOfSequence(id, mark, expected, TAKEN, "E-SGC-136",
                    "is taken by another transaction", "A resend repeats the same transaction with the same "
                            + "idempotency key; send a new transaction with the sequence number {{expected}}."));
        }
        if (mark.sequence() > expected) {
            return Optional.of(outOfSequence(id, mark, expected, OUT_OF_ORDER, "E-SGC-135",
                    "leaves a gap", "Send the missing transactions from the sequence number {{expected}} first, and "
                            + "send a producer's writes over one connection when their order matters."));
        }
        final int inFlight = session == null || mark.epoch() > epoch ? 0 : session.inFlight().size();
        if (inFlight >= this.maxInFlight) {
            return Optional.of(new IntakeRefusal("producer-in-flight", id.producer(), TOO_MANY_IN_FLIGHT,
                    ErrorMessage.error("E-SGC-138")
                            .message("The producer {{producer}} has {{count}} transactions in the schema {{schema}} "
                                    + "that wait for the apply, its limit.", id.producer(), inFlight, id.schema())
                            .mitigation("Wait until the gateway applied some of them, then send the transaction "
                                    + "again with the same sequence number; the limit is "
                                    + "sgc.gateway.buffer.producer-max-in-flight.")
                            .toString()));
        }
        return Optional.empty();
    }

    private static IntakeRefusal outOfSequence(final Id id, final ProducerMark mark, final long expected,
            final String sqlState, final String code, final String what, final String mitigation) {
        return new IntakeRefusal("producer-sequence", id.producer(), sqlState, ErrorMessage.error(code)
                .message("The sequence number {{sequence}} of the producer {{producer}} in the schema {{schema}} "
                        + what + ": the expected sequence number is {{expected}}.", mark.sequence(), id.producer(),
                        id.schema(), expected)
                .mitigation(mitigation, expected).toString());
    }

    /**
     * Records a write that {@link #refusal} took.
     *
     * @param id       the producer session
     * @param mark     the write's producer mark
     * @param position the position the write took in its schema's log
     */
    public void took(final Id id, final ProducerMark mark, final long position) {
        final Session session = this.sessions.get(id);
        final NavigableSet<Long> inFlight = session == null || mark.epoch() > session.epoch() ? new TreeSet<>()
                : new TreeSet<>(session.inFlight());
        inFlight.add(position);
        this.sessions.remove(id);
        this.sessions.put(id, new Session(mark.epoch(), mark.sequence(), inFlight));
        if (this.sessions.size() > this.maxSessions) {
            this.sessions.entrySet().stream().filter(oldest -> oldest.getValue().inFlight().isEmpty()).findFirst()
                    .map(Map.Entry::getKey).ifPresent(this.sessions::remove);
        }
    }

    /**
     * Frees the in-flight transactions of a schema up to its applied position.
     *
     * @param reference the schema's reference
     * @param schema    the schema
     * @param position  the applied position
     */
    public void applied(final String reference, final String schema, final long position) {
        this.sessions.replaceAll((id, session) -> id.reference().equals(reference) && id.schema().equals(schema)
                && !session.inFlight().isEmpty() && session.inFlight().first() <= position
                        ? new Session(session.epoch(), session.sequence(), session.inFlight().tailSet(position, false))
                        : session);
    }

    /** @return every producer session, oldest write first, for the instance group's snapshot */
    public Map<Id, Session> sessions() {
        return java.util.Collections.unmodifiableMap(new LinkedHashMap<>(this.sessions));
    }

    /**
     * @param id      a producer session from a snapshot
     * @param session its state
     */
    public void restore(final Id id, final Session session) {
        this.sessions.put(id, session);
    }

    /** Forgets every session, before a snapshot is restored. */
    public void clear() {
        this.sessions.clear();
    }

}
