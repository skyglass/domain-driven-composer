package io.github.skyglass.ddc.gateway.operations.internal.adapter.raft;

import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import io.github.skyglass.ddc.gateway.operations.application.service.InstanceLeaderElectorUseCase;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

/** The instance group in metrics (ADR-196): the term, whether this instance leads, and how many peers it knows. */
@PrimaryAdapter
@Component
@ConditionalOnProperty("ddc.gateway.instance-group.instance-id")
class InstanceGroupMetrics {

    InstanceGroupMetrics(final InstanceLeaderElectorUseCase elector, final MeterRegistry registry) {
        Gauge.builder("ddc.gateway.instance-group.term", elector, current -> current.status().term())
                .description("The current term of the instance group").register(registry);
        Gauge.builder("ddc.gateway.instance-group.leader", elector, current -> current.status().leads() ? 1 : 0)
                .description("Whether this instance leads the instance group").register(registry);
        Gauge.builder("ddc.gateway.instance-group.peers", elector, current -> current.status().peers().size())
                .description("How many peers this instance knows in the instance group").register(registry);
        Gauge.builder("ddc.gateway.instance-group.ready", elector, current -> current.status().ready() ? 1 : 0)
                .description("Whether this instance knows a leader of the instance group").register(registry);
    }
}
