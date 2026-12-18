package net.skycomposer.sgc.gateway.access.internal.adapter.scheduler;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import net.skycomposer.sgc.gateway.LeaderJobFailure;
import net.skycomposer.sgc.gateway.LeaderJobFailureScope;
import net.skycomposer.sgc.gateway.LeaderJobRegistrar;
import net.skycomposer.sgc.gateway.LeaderJobRegistration;
import net.skycomposer.sgc.gateway.LeaderJobSettings;
import net.skycomposer.sgc.gateway.access.application.port.GrantCatalog;
import net.skycomposer.sgc.gateway.access.application.port.GrantSnapshots;
import net.skycomposer.sgc.gateway.access.application.service.GrantSnapshotRefresherUseCase;

/**
 * Refreshes the grant snapshots of the buffered schemas on the leader, every
 * {@code sgc.gateway.authorization.snapshot-interval} (ADR-146).
 */
@Configuration(proxyBeanMethods = false)
@PrimaryAdapter
public class GrantSnapshotRefreshJob {
    /** The job's stable name. */
    public static final String NAME = "grant-snapshot-refresh";

    @Bean
    GrantSnapshotRefresherUseCase grantSnapshotRefresherUseCase(final GrantCatalog catalog,
            final GrantSnapshots snapshots,
            @Value("${sgc.gateway.authorization.snapshot-max-age}") final Duration maxAge,
            @Value("${sgc.gateway.authorization.snapshot-min-interval}") final Duration minInterval) {
        return new GrantSnapshotRefresherUseCase(catalog, snapshots, Instant::now, maxAge, minInterval);
    }

    // [impl -> dsn~grant-snapshot-as-events~1]
    @Bean(destroyMethod = "close")
    LeaderJobRegistration grantSnapshotRefresh(final LeaderJobRegistrar registrar,
            final GrantSnapshotRefresherUseCase refresher,
            @Value("${sgc.gateway.authorization.snapshot-interval}") final Duration interval,
            @Value("${sgc.gateway.authorization.snapshot-max-age}") final Duration maxAge) {
        return registrar.register(new LeaderJobSettings(NAME, interval, maxAge), () -> run(refresher));
    }

    static List<String> run(final GrantSnapshotRefresherUseCase refresher) throws LeaderJobFailure {
        final List<String> failed = refresher.refresh();
        if (!failed.isEmpty()) {
            throw new LeaderJobFailure(LeaderJobFailureScope.DEPENDENCY,
                    "The grant snapshot could not read the catalogs of the references " + failed + ".", null);
        }
        return failed;
    }
}
