package net.skycomposer.sgc.gateway.logapply.application.service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;

import net.skycomposer.sgc.database.spi.LogApplier;
import net.skycomposer.sgc.database.spi.ProviderException;
import net.skycomposer.sgc.ddd.ApplicationService;
import net.skycomposer.sgc.gateway.BufferedRegistrations;
import net.skycomposer.sgc.gateway.DeadLetterNotices;
import net.skycomposer.sgc.errors.ErrorMessage;
import net.skycomposer.sgc.gateway.LoggedAsynchronousWrites;
import net.skycomposer.sgc.gateway.LoggedAsynchronousWrites.Logged;
import net.skycomposer.sgc.gateway.LoggedAsynchronousWrites.SchemaLog;
import net.skycomposer.sgc.gateway.ReferenceLogAppliers;
import net.skycomposer.sgc.gateway.logapply.application.port.ApplyMetrics;
import net.skycomposer.sgc.gateway.logapply.application.port.DeadLetterAnnouncements;
import net.skycomposer.sgc.gateway.logapply.domain.BufferedApplyBatch;
import net.skycomposer.sgc.gateway.logapply.domain.BufferedDeadLetter;
import net.skycomposer.sgc.gateway.logapply.domain.BufferedRegistrationEnd;
import net.skycomposer.sgc.gateway.logapply.domain.UnchangedWrite;
import net.skycomposer.sgc.gateway.logapply.domain.WriteDeadline;

/**
 * Applies the buffered schemas' write logs on the leader (ADR-149, ADR-210): for each schema behind its log, batch
 * after batch from its applied position, each in one database commit with the leader's term as the fence. A conflict
 * ends the schema's run, which the next run continues at the conflicting transaction; a fence ends the whole run; a
 * reference that cannot be reached is skipped until the next run. After the logs, it ends the registration of each
 * schema the apply login can no longer use once its log is applied; the apply follows the log, never the registration.
 */
@ApplicationService
public class BufferedBatchApplierUseCase {
    private static final System.Logger LOGGER = System.getLogger(BufferedBatchApplierUseCase.class.getName());
    /** How many batches one run applies to a schema at most, so a long log does not hold the run. */
    static final int MAX_BATCHES_PER_RUN = 100;
    /** Who ends a registration, for the audit. */
    static final String ENDED_BY = "gateway apply";

    private final LoggedAsynchronousWrites log;
    private final ReferenceLogAppliers appliers;
    private final LongSupplier term;
    private final BufferedApplyBatch.Limits limits;
    private final ApplyMetrics metrics;
    private final DeadLetterAnnouncements announcements;
    private final BufferedRegistrations registrations;
    private final long registrationCheckNanos;
    private final LongSupplier nanoTime;
    private final java.time.Clock clock = java.time.Clock.systemUTC();
    private long lastRegistrationCheck;
    private boolean registrationsChecked;

    /**
     * What one run did.
     *
     * @param applied           the log transactions it applied
     * @param deadLetters       the log transactions it kept as dead letters
     * @param conflicts         the batches a conflict stopped
     * @param fenced            whether a newer leader fenced it
     * @param failedReferences  the references it could not apply to
     * @param endedRegistrations the registrations it ended
     */
    public record Run(int applied, int deadLetters, int conflicts, boolean fenced, List<String> failedReferences,
            int endedRegistrations) {
        /** Copies the references. */
        public Run {
            failedReferences = List.copyOf(failedReferences);
        }

        /**
         * A run that ended no registration.
         *
         * @param applied          the log transactions it applied
         * @param deadLetters      the log transactions it kept as dead letters
         * @param conflicts        the batches a conflict stopped
         * @param fenced           whether a newer leader fenced it
         * @param failedReferences the references it could not apply to
         */
        public Run(final int applied, final int deadLetters, final int conflicts, final boolean fenced,
                final List<String> failedReferences) {
            this(applied, deadLetters, conflicts, fenced, failedReferences, 0);
        }
    }

    /**
     * @param log      the buffered schemas' write logs
     * @param appliers the reference databases' apply sessions
     * @param term     the leader's term
     * @param limits   the batch limits
     * @param metrics       the batch measurements
     * @param announcements where every instance learns of the dead letters
     * @param registrations the buffered schemas' registrations
     */
    public BufferedBatchApplierUseCase(final LoggedAsynchronousWrites log, final ReferenceLogAppliers appliers,
            final LongSupplier term, final BufferedApplyBatch.Limits limits, final ApplyMetrics metrics,
            final DeadLetterAnnouncements announcements, final BufferedRegistrations registrations) {
        this(log, appliers, term, limits, metrics, announcements, registrations, Duration.ZERO, System::nanoTime);
    }

    /**
     * @param log                       the buffered schemas' write logs
     * @param appliers                  the reference databases' apply sessions
     * @param term                      the leader's term
     * @param limits                    the batch limits
     * @param metrics                   the batch measurements
     * @param announcements             where every instance learns of the dead letters
     * @param registrations             the buffered schemas' registrations
     * @param registrationCheckInterval how often at most a run asks whether the registered schemas are still usable
     * @param nanoTime                  the clock of the interval
     */
    public BufferedBatchApplierUseCase(final LoggedAsynchronousWrites log, final ReferenceLogAppliers appliers,
            final LongSupplier term, final BufferedApplyBatch.Limits limits, final ApplyMetrics metrics,
            final DeadLetterAnnouncements announcements, final BufferedRegistrations registrations,
            final Duration registrationCheckInterval, final LongSupplier nanoTime) {
        this.registrationCheckNanos = registrationCheckInterval.toNanos();
        this.nanoTime = Objects.requireNonNull(nanoTime, "nanoTime must not be null");
        this.log = Objects.requireNonNull(log, "log must not be null");
        this.appliers = Objects.requireNonNull(appliers, "appliers must not be null");
        this.term = Objects.requireNonNull(term, "term must not be null");
        this.limits = Objects.requireNonNull(limits, "limits must not be null");
        this.metrics = Objects.requireNonNull(metrics, "metrics must not be null");
        this.announcements = Objects.requireNonNull(announcements, "announcements must not be null");
        this.registrations = Objects.requireNonNull(registrations, "registrations must not be null");
    }

    /** @return what the run did */
    // [impl -> dsn~batched-apply-isolates-a-failing-transaction~1]
    public Run applyAll() {
        final Map<String, List<SchemaLog>> behind = this.log.logs().stream()
                .filter(schemaLog -> schemaLog.lastPosition() > 0)
                .collect(Collectors.groupingBy(SchemaLog::reference, TreeMap::new, Collectors.toList()));
        final Tally tally = new Tally();
        for (final Map.Entry<String, List<SchemaLog>> reference : behind.entrySet()) {
            try {
                final Optional<LogApplier.ApplySession> opened = this.appliers.open(reference.getKey());
                if (opened.isPresent()) {
                    try (LogApplier.ApplySession session = opened.get()) {
                        for (final SchemaLog schemaLog : reference.getValue()) {
                            if (!tally.fenced) {
                                applySchema(session, schemaLog, tally);
                            }
                        }
                    }
                }
            } catch (final ProviderException | RuntimeException failure) {
                failed(reference.getKey(), failure, tally);
            }
            if (tally.fenced) {
                break;
            }
        }
        if (!tally.fenced && registrationCheckDue()) {
            endRegistrations(tally);
        }
        return new Run(tally.applied, tally.deadLetters, tally.conflicts, tally.fenced, tally.failed, tally.ended);
    }

    /** @return whether a registration check is due: at the first run, and then once per interval at most */
    private boolean registrationCheckDue() {
        final long now = this.nanoTime.getAsLong();
        if (this.registrationsChecked && now - this.lastRegistrationCheck < this.registrationCheckNanos) {
            return false;
        }
        this.registrationsChecked = true;
        this.lastRegistrationCheck = now;
        return true;
    }

    private static void failed(final String reference, final Exception failure, final Tally tally) {
        if (!tally.failed.contains(reference)) {
            tally.failed.add(reference);
        }
        LOGGER.log(System.Logger.Level.WARNING, () -> ErrorMessage.warning("W-SGC-114")
                .message("The gateway could not apply the write log of reference {{reference}}: {{reason}}.",
                        reference, failure.getMessage())
                .mitigation("Check the apply login of the reference and the apply schema; the next run "
                        + "retries from the applied position, and nothing is lost.")
                .toString());
    }

    /**
     * Ends the registration of each schema the apply login can no longer use, once its log is applied; the log's last
     * position is read after the database's answer, so a transaction appended meanwhile keeps the registration.
     */
    // [impl -> dsn~buffered-asynchronous-writes~1]
    private void endRegistrations(final Tally tally) {
        for (final Map.Entry<String, Set<String>> reference : new TreeMap<>(this.registrations.registered())
                .entrySet()) {
            if (tally.failed.contains(reference.getKey())) {
                continue;
            }
            try {
                final Optional<LogApplier.ApplySession> opened = this.appliers.open(reference.getKey());
                if (opened.isPresent()) {
                    try (LogApplier.ApplySession session = opened.get()) {
                        endUnusable(session, reference.getKey(), reference.getValue(), tally);
                    }
                }
            } catch (final ProviderException | RuntimeException failure) {
                failed(reference.getKey(), failure, tally);
            }
        }
    }

    private void endUnusable(final LogApplier.ApplySession session, final String reference, final Set<String> schemas,
            final Tally tally) throws ProviderException {
        final Set<String> usable = session.usable(schemas);
        for (final String schema : new java.util.TreeSet<>(schemas)) {
            if (!usable.contains(schema)) {
                final long applied = session.position(schema);
                final long last = this.log.logs().stream().filter(schemaLog -> schemaLog.reference().equals(reference)
                        && schemaLog.schema().equals(schema)).mapToLong(SchemaLog::lastPosition).max().orElse(0);
                final Optional<BufferedRegistrationEnd> end = BufferedRegistrationEnd.decide(reference, schema, false,
                        applied, last);
                if (end.isPresent() && this.registrations.end(reference, schema, ENDED_BY)) {
                    tally.ended++;
                    LOGGER.log(System.Logger.Level.WARNING, end.get()::warning);
                }
            }
        }
    }

    private void applySchema(final LogApplier.ApplySession session, final SchemaLog schemaLog, final Tally tally)
            throws ProviderException {
        long position = session.position(schemaLog.schema());
        for (int batches = 0; position < schemaLog.lastPosition() && batches < MAX_BATCHES_PER_RUN; ++batches) {
            final List<Logged> unapplied = this.log.after(schemaLog.reference(), schemaLog.schema(), position,
                    this.limits.maxTransactions());
            if (unapplied.isEmpty()) {
                return;
            }
            final BufferedApplyBatch batch = BufferedApplyBatch.of(unapplied, this.limits);
            final long started = System.nanoTime();
            final java.time.Instant now = this.clock.instant();
            final LogApplier.BatchApplied applied = session.apply(new LogApplier.Batch(schemaLog.schema(),
                    this.term.getAsLong(), batch.members().stream().map(logged -> member(logged, now)).toList()));
            this.metrics.batch(schemaLog.reference(), schemaLog.schema(), applied,
                    Duration.ofNanos(System.nanoTime() - started));
            count(schemaLog, batch, applied, tally);
            if (applied.position() > position) {
                this.log.applied(schemaLog.reference(), schemaLog.schema(), applied.position(), session.outcomes(
                        schemaLog.schema(), this.log.appliedPosition(schemaLog.reference(), schemaLog.schema())));
            }
            final Optional<LogApplier.StopKind> stopped = applied.stop().map(LogApplier.Stop::kind);
            if (stopped.isPresent()) {
                if (stopped.get() == LogApplier.StopKind.FENCED) {
                    tally.fenced = true;
                } else {
                    tally.conflicts++;
                }
                return;
            }
            position = applied.position();
        }
    }

    private void count(final SchemaLog schemaLog, final BufferedApplyBatch batch,
            final LogApplier.BatchApplied applied, final Tally tally) {
        for (final LogApplier.MemberApplied member : applied.members()) {
            if (member.outcome() == LogApplier.Outcome.APPLIED) {
                tally.applied++;
                if (member.unchangedWrites() > 0) {
                    warnUnchanged(schemaLog, batch, member);
                }
            } else if (member.outcome() == LogApplier.Outcome.DEAD_LETTER) {
                tally.deadLetters++;
                final String transactionId = batch.members().stream()
                        .filter(logged -> logged.position() == member.position()).findFirst()
                        .map(Logged::transactionId).orElse("");
                final BufferedDeadLetter deadLetter = new BufferedDeadLetter(schemaLog.reference(),
                        schemaLog.schema(), member.position(), transactionId, member.sqlState().orElse(""));
                LOGGER.log(System.Logger.Level.WARNING, deadLetter::warning);
                this.announcements.announce(deadLetter);
            }
        }
    }

    /** Logs a transaction whose statements changed no row: a signal of a lost update, never a refusal. */
    // [impl -> dsn~batched-apply-isolates-a-failing-transaction~1]
    private static void warnUnchanged(final SchemaLog schemaLog, final BufferedApplyBatch batch,
            final LogApplier.MemberApplied member) {
        final Optional<Logged> logged = batch.members().stream()
                .filter(candidate -> candidate.position() == member.position()).findFirst();
        UnchangedWrite.of(schemaLog.schema(), logged.map(Logged::transactionId).orElse(""),
                logged.flatMap(Logged::idempotencyKey), true, member.rowCounts())
                .ifPresent(unchanged -> LOGGER.log(System.Logger.Level.WARNING, unchanged::warning));
    }

    private static LogApplier.Member member(final Logged logged, final java.time.Instant started) {
        return new LogApplier.Member(logged.position(), logged.transactionId(), logged.idempotencyKey(),
                logged.searchPath(), logged.writes(), new WriteDeadline(logged.transactionId(), logged.deadline())
                        .passed(started).map(message -> new LogApplier.DeadLetter(DeadLetterNotices.DEADLINE_SQLSTATE,
                                message)));
    }

    private static final class Tally {
        private int applied;
        private int deadLetters;
        private int conflicts;
        private boolean fenced;
        private int ended;
        private final List<String> failed = new ArrayList<>();
    }
}
