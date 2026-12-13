package io.github.skyglass.ddc.gateway.operations.internal.adapter.raft;

import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import io.github.skyglass.ddc.gateway.operations.application.service.InstanceLeaderElectorUseCase;
import io.github.skyglass.ddc.gateway.operations.domain.GroupStatus;

/**
 * Shows in readiness what this instance knows of the instance group (ADR-196): its leader, the term, the peers, and
 * this peer's role; an instance that knows no leader is out of service. Without
 * {@code ddc.gateway.instance-group.instance-id} the group is off and the instance is ready without it.
 */
@PrimaryAdapter
@Component("instanceGroupHealthIndicator")
class InstanceGroupHealthIndicator implements HealthIndicator {
    private final ObjectProvider<InstanceLeaderElectorUseCase> elector;

    InstanceGroupHealthIndicator(final ObjectProvider<InstanceLeaderElectorUseCase> elector) {
        this.elector = elector;
    }

    // [impl -> dsn~raft-groups-coordinate-the-gateway~1]
    @Override
    public Health health() {
        final InstanceLeaderElectorUseCase group = this.elector.getIfAvailable();
        if (group == null) {
            return Health.up().withDetail("enabled", false).build();
        }
        final GroupStatus status = group.status();
        final Health.Builder health = status.ready() ? Health.up() : Health.outOfService();
        health.withDetail("peer", status.peer()).withDetail("role", status.role().name())
                .withDetail("term", status.term()).withDetail("peers", status.peers());
        status.knownLeader().ifPresentOrElse(leader -> health.withDetail("leader", leader),
                () -> health.withDetail("reason", "This instance knows no leader of the instance group; a majority of "
                        + "the peers in ddc.gateway.instance-group.peers must run."));
        return health.build();
    }
}
