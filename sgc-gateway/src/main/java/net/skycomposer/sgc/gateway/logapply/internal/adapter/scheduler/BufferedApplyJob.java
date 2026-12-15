package net.skycomposer.sgc.gateway.logapply.internal.adapter.scheduler;

import java.time.Duration;

import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

import net.skycomposer.sgc.gateway.InstanceGroupEntries;
import net.skycomposer.sgc.gateway.LeaderJobFailure;
import net.skycomposer.sgc.gateway.LeaderJobFailureScope;
import net.skycomposer.sgc.gateway.LeaderJobRegistrar;
import net.skycomposer.sgc.gateway.LeaderJobRegistration;
import net.skycomposer.sgc.gateway.LeaderJobSettings;
import net.skycomposer.sgc.gateway.LoggedAsynchronousWrites;
import net.skycomposer.sgc.gateway.ReferenceLogAppliers;
import net.skycomposer.sgc.gateway.logapply.application.port.ApplyMetrics;
import net.skycomposer.sgc.gateway.logapply.application.port.DeadLetterAnnouncements;
import net.skycomposer.sgc.gateway.logapply.application.service.BufferedBatchApplierUseCase;
import net.skycomposer.sgc.gateway.logapply.domain.BufferedApplyBatch;

/** Runs the apply of the buffered schemas' write logs on the leader, every {@code sgc.gateway.buffer.apply.period}. */
@Configuration(proxyBeanMethods = false)
@PrimaryAdapter
public class BufferedApplyJob {
    /** The job's stable name. */
    public static final String NAME = "buffered-batch-apply";

    @Bean
    BufferedBatchApplierUseCase bufferedBatchApplierUseCase(final LoggedAsynchronousWrites log,
            final ReferenceLogAppliers appliers, final ObjectProvider<InstanceGroupEntries> group,
            final ApplyMetrics metrics, final DeadLetterAnnouncements announcements,
            @Value("${sgc.gateway.buffer.apply.max-transactions:100}") final int maxTransactions,
            @Value("${sgc.gateway.buffer.apply.max-statements:1000}") final int maxStatements,
            @Value("${sgc.gateway.buffer.apply.max-bytes:8MB}") final DataSize maxBytes) {
        return new BufferedBatchApplierUseCase(log, appliers, () -> {
            final InstanceGroupEntries entries = group.getIfAvailable();
            return entries == null ? 0 : entries.term();
        }, new BufferedApplyBatch.Limits(maxTransactions, maxStatements, maxBytes.toBytes()), metrics,
                announcements);
    }

    // [impl -> dsn~batched-apply-isolates-a-failing-transaction~1]
    @Bean(destroyMethod = "close")
    LeaderJobRegistration bufferedBatchApply(final LeaderJobRegistrar registrar,
            final BufferedBatchApplierUseCase applier,
            @Value("${sgc.gateway.buffer.apply.period:1s}") final Duration period) {
        return registrar.register(new LeaderJobSettings(NAME, period, period.multipliedBy(30)), () -> run(applier));
    }

    static void run(final BufferedBatchApplierUseCase applier) throws LeaderJobFailure {
        final BufferedBatchApplierUseCase.Run run = applier.applyAll();
        if (!run.failedReferences().isEmpty()) {
            throw new LeaderJobFailure(LeaderJobFailureScope.DEPENDENCY,
                    "The apply could not reach the references " + run.failedReferences() + ".", null);
        }
    }
}
