package io.github.skyglass.ddc.gateway.operations.application.service;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import io.github.skyglass.ddc.ddd.ApplicationService;
import io.github.skyglass.ddc.gateway.ExpiringRecords;
import io.github.skyglass.ddc.gateway.operations.application.port.LeaderTermFence;
import org.springframework.transaction.annotation.Transactional;

import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * Purges the operational records that ended longer than the retention ago (ADR-159): every {@link ExpiringRecords} a
 * module offers, at most one batch of each per run, so a run is one short transaction and a large backlog shrinks over
 * the next runs. It runs on the leader only, and its transaction is fenced by the leader's term (ADR-201).
 */
@ApplicationService
public class OldRecordPurgerUseCase {
    private static final Logger LOG = System.getLogger(OldRecordPurgerUseCase.class.getName());
    private final List<ExpiringRecords> records;
    private final Duration retention;
    private final int batchSize;
    private final Clock clock;
    private final LeaderTermFence fence;

    /**
     * @param records every kind of record that expires
     * @param retention how long a record stays after it ended
     * @param batchSize most records of each kind deleted in one run
     * @param clock the time the retention counts from
     * @param fence refuses the run of a former leader
     */
    public OldRecordPurgerUseCase(final List<ExpiringRecords> records, final Duration retention, final int batchSize,
            final Clock clock, final LeaderTermFence fence) {
        this.records = List.copyOf(records);
        this.retention = Objects.requireNonNull(retention, "retention must not be null");
        if (batchSize < 1) {
            throw new IllegalArgumentException(ErrorMessage.error("E-DDC-3")
                    .message("The purge's batch size must be at least 1, but is {{batchSize}}.", batchSize)
                    .mitigation("Set ddc.gateway.purge.batch-size to 1 or more.").toString());
        }
        this.batchSize = batchSize;
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.fence = Objects.requireNonNull(fence, "fence must not be null");
    }

    /** @return how many records of each kind were deleted */
    // [impl -> dsn~old-records-purged-after-their-retention~1]
    @Transactional
    public Map<String, Integer> purge() {
        this.fence.admit();
        final Instant cutoff = clock.instant().minus(retention);
        final Map<String, Integer> deleted = new LinkedHashMap<>();
        for (final ExpiringRecords kind : records) {
            deleted.put(kind.name(), kind.deleteEndedBefore(cutoff, batchSize));
        }
        LOG.log(Level.INFO, "The record purge deleted what ended before {0}: {1}", cutoff, deleted);
        return deleted;
    }
}
