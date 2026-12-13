package io.github.skyglass.ddc.gateway.operations.internal.adapter.scheduler;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

import io.github.skyglass.ddc.gateway.ExpiringRecords;
import io.github.skyglass.ddc.gateway.LeaderJobRegistrar;
import io.github.skyglass.ddc.gateway.LeaderJobSettings;
import io.github.skyglass.ddc.gateway.LeaderJobFailure;
import io.github.skyglass.ddc.gateway.LeaderJobFailureScope;
import io.github.skyglass.ddc.gateway.LeaderJobRegistration;
import io.github.skyglass.ddc.gateway.operations.application.port.LeaderTermFence;
import io.github.skyglass.ddc.gateway.operations.application.service.OldRecordPurgerUseCase;
import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Runs the record purge as a leader job on the shared scheduler (ADR-158, ADR-159). */
@Configuration(proxyBeanMethods = false)
@PrimaryAdapter
public class RecordPurgeJob {
    /** The name of the purge job. */
    public static final String NAME = "record-purge";

    /**
     * @param records every kind of record that expires
     * @param retention how long a record stays after it ended
     * @param batchSize most records of each kind deleted in one run
     * @param fence refuses the run of a former leader
     * @return the use case
     */
    @Bean
    public OldRecordPurgerUseCase oldRecordPurgerUseCase(final List<ExpiringRecords> records,
            @Value("${ddc.gateway.purge.retention}") final Duration retention,
            @Value("${ddc.gateway.purge.batch-size}") final int batchSize, final LeaderTermFence fence) {
        return new OldRecordPurgerUseCase(records, retention, batchSize, Clock.systemUTC(), fence);
    }

    /**
     * @param registrar the registrar of leader jobs
     * @param purge the use case
     * @param interval how often the purge runs
     * @return the job, closed with the application
     */
    // [impl -> dsn~old-records-purged-after-their-retention~1]
    @Bean(destroyMethod = "close")
    public LeaderJobRegistration recordPurge(final LeaderJobRegistrar registrar, final OldRecordPurgerUseCase purge,
            @Value("${ddc.gateway.purge.interval}") final Duration interval) {
        return registrar.register(new LeaderJobSettings(NAME, interval, interval.multipliedBy(3)), () -> run(purge));
    }

    /**
     * @param purge the use case
     * @throws LeaderJobFailure a dependency's failure when the configuration database cannot be reached, which moves
     *                          nothing, because every instance sees the same outage
     */
    static void run(final OldRecordPurgerUseCase purge) throws LeaderJobFailure {
        try {
            purge.purge();
        } catch (final DataAccessResourceFailureException | TransientDataAccessException failure) {
            throw new LeaderJobFailure(LeaderJobFailureScope.DEPENDENCY,
                    "The configuration database is unavailable to the record purge.", failure);
        }
    }
}
