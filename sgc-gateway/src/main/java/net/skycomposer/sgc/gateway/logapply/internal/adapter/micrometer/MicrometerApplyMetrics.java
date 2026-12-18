package net.skycomposer.sgc.gateway.logapply.internal.adapter.micrometer;

import java.time.Duration;
import java.util.Locale;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import net.skycomposer.sgc.database.spi.LogApplier;
import net.skycomposer.sgc.gateway.logapply.application.port.ApplyMetrics;

/**
 * The apply's batches in Micrometer, tagged by reference, schema, and outcome in lower case:
 * {@code sgc.buffer.apply.batch.duration}, {@code .transactions}, and {@code .commit}, the transactions in
 * {@code sgc.buffer.apply.transactions}, the conflicts in {@code sgc.buffer.apply.conflicts}, and the statements that
 * changed no row in {@code sgc.gateway.apply.unchanged-writes}.
 */
@SecondaryAdapter
@Component
class MicrometerApplyMetrics implements ApplyMetrics {
    static final String PREFIX = "sgc.buffer.apply.";
    /** The statements of applied transactions that changed no row. */
    static final String UNCHANGED_WRITES = "sgc.gateway.apply.unchanged-writes";

    private static final String REFERENCE = "reference";
    private static final String SCHEMA = "schema";
    private static final String OUTCOME = "outcome";

    private final MeterRegistry registry;

    MicrometerApplyMetrics(final MeterRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void batch(final String reference, final String schema, final LogApplier.BatchApplied applied,
            final Duration duration) {
        final String outcome = outcome(applied);
        Timer.builder(PREFIX + "batch.duration").tags(REFERENCE, reference, SCHEMA, schema, OUTCOME, outcome)
                .register(this.registry).record(duration);
        Timer.builder(PREFIX + "batch.commit").tags(REFERENCE, reference, SCHEMA, schema)
                .register(this.registry).record(applied.commitTime());
        DistributionSummary.builder(PREFIX + "batch.transactions")
                .tags(REFERENCE, reference, SCHEMA, schema, OUTCOME, outcome).register(this.registry)
                .record(applied.members().size());
        for (final LogApplier.MemberApplied member : applied.members()) {
            this.registry.counter(PREFIX + "transactions", REFERENCE, reference, SCHEMA, schema, OUTCOME,
                    member.outcome().name().toLowerCase(Locale.ROOT)).increment();
        }
        final double unchanged = applied.members().stream().mapToDouble(LogApplier.MemberApplied::unchangedWrites)
                .sum();
        this.registry.counter(UNCHANGED_WRITES, REFERENCE, reference, SCHEMA, schema).increment(unchanged);
        applied.stop().filter(stop -> stop.kind() == LogApplier.StopKind.CONFLICT)
                .ifPresent(stop -> this.registry.counter(PREFIX + "conflicts", REFERENCE, reference, SCHEMA,
                        schema).increment());
    }

    /** @return committed, partly_committed, or rolled_back (ADR-210) */
    static String outcome(final LogApplier.BatchApplied applied) {
        final boolean committedAny = applied.members().stream()
                .anyMatch(member -> member.outcome() != LogApplier.Outcome.ALREADY_APPLIED);
        if (applied.stop().isEmpty()) {
            return committedAny ? "committed" : "rolled_back";
        }
        return committedAny ? "partly_committed" : "rolled_back";
    }
}
