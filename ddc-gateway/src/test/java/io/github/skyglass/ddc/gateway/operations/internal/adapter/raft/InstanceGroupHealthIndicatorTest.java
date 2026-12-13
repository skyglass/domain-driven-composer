package io.github.skyglass.ddc.gateway.operations.internal.adapter.raft;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

import io.github.skyglass.ddc.gateway.operations.application.port.InstanceGroup;
import io.github.skyglass.ddc.gateway.operations.application.service.InstanceLeaderElectorUseCase;
import io.github.skyglass.ddc.gateway.operations.domain.CommittedEntry;
import io.github.skyglass.ddc.gateway.operations.domain.GroupEntry;
import io.github.skyglass.ddc.gateway.operations.domain.GroupStatus;
import io.github.skyglass.ddc.gateway.operations.domain.PeerRole;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class InstanceGroupHealthIndicatorTest {
    private static InstanceLeaderElectorUseCase elector(final GroupStatus status) {
        return new InstanceLeaderElectorUseCase(new InstanceGroup() {
            @Override
            public CompletableFuture<CommittedEntry> propose(final GroupEntry entry) {
                return CompletableFuture.completedFuture(new CommittedEntry(1, 1));
            }

            @Override
            public GroupStatus status() {
                return status;
            }
        });
    }

    private static Health health(final InstanceLeaderElectorUseCase elector) {
        final StaticListableBeanFactory beans = elector == null ? new StaticListableBeanFactory()
                : new StaticListableBeanFactory(Map.of("elector", elector));
        return new InstanceGroupHealthIndicator(beans.getBeanProvider(InstanceLeaderElectorUseCase.class)).health();
    }

    @Test
    void isUpAndSaysSoWhenTheGroupIsOff() {
        final Health health = health(null);
        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry("enabled", false);
    }

    // [utest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Test
    void showsTheLeaderTermPeersAndRole() {
        final Health health = health(elector(new GroupStatus("gw-2", "gw-1", 4, List.of("gw-1", "gw-2", "gw-3"),
                PeerRole.FOLLOWER)));
        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry("leader", "gw-1").containsEntry("term", 4L)
                .containsEntry("role", "FOLLOWER").containsEntry("peer", "gw-2")
                .containsEntry("peers", List.of("gw-1", "gw-2", "gw-3"));
    }

    @Test
    void isOutOfServiceWithoutALeaderAndNamesTheMajority() {
        final Health health = health(elector(new GroupStatus("gw-2", null, 5, List.of("gw-1", "gw-2", "gw-3"),
                PeerRole.CANDIDATE)));
        assertThat(health.getStatus()).isEqualTo(Status.OUT_OF_SERVICE);
        assertThat(health.getDetails().get("reason")).asString().contains("majority of the peers");
    }

    @Test
    void gaugesShowTheStatus() {
        final SimpleMeterRegistry registry = new SimpleMeterRegistry();
        new InstanceGroupMetrics(elector(new GroupStatus("gw-1", "gw-1", 7, List.of("gw-1", "gw-2"),
                PeerRole.LEADER)), registry);
        assertThat(registry.get("ddc.gateway.instance-group.term").gauge().value()).isEqualTo(7);
        assertThat(registry.get("ddc.gateway.instance-group.leader").gauge().value()).isEqualTo(1);
        assertThat(registry.get("ddc.gateway.instance-group.peers").gauge().value()).isEqualTo(2);
        assertThat(registry.get("ddc.gateway.instance-group.ready").gauge().value()).isEqualTo(1);
    }

    @Test
    void gaugesShowAFollowerWithoutLeader() {
        final SimpleMeterRegistry registry = new SimpleMeterRegistry();
        new InstanceGroupMetrics(elector(new GroupStatus("gw-2", null, 7, List.of(), PeerRole.CANDIDATE)), registry);
        assertThat(registry.get("ddc.gateway.instance-group.leader").gauge().value()).isZero();
        assertThat(registry.get("ddc.gateway.instance-group.ready").gauge().value()).isZero();
    }
}
