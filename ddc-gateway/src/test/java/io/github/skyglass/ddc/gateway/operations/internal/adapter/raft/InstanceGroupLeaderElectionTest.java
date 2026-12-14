package io.github.skyglass.ddc.gateway.operations.internal.adapter.raft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** One instance alone leads its group: its leadership starts jobs, and its heartbeats are committed and read back. */
class InstanceGroupLeaderElectionTest {
    private static final Duration WAIT = Duration.ofSeconds(10);

    // [utest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Test
    void notifiesTheLeadershipCommitsHeartbeatsAndHasNoPeerToTransferTo(@TempDir final Path directory) {
        final List<Boolean> seen = new ArrayList<>();
        try (InstanceGroupPeers peers = InstanceGroupPeers.alone(directory).with(LeaderJobHeartbeats::new)) {
            peers.startAll();
            peers.awaitLeader(WAIT).orElseThrow();
            final InstanceGroupLeaderElection election = peers.leaderElection("gw-1");
            election.observeLeadership(seen::add);
            assertThat(InstanceGroupPeers.await(() -> seen.contains(true), WAIT)).isTrue();
            election.recordSuccess("purge", Instant.EPOCH.plusSeconds(7));
            assertThat(election.lastSuccess("purge")).contains(Instant.EPOCH.plusSeconds(7));
            assertThat(election.transferLeadership()).isFalse();
            assertThat(election.requestTimeout()).isPositive();
            peers.stop("gw-1");
            assertThat(seen).last().isEqualTo(false);
            assertThatThrownBy(() -> election.recordSuccess("purge", Instant.EPOCH)).hasMessageStartingWith("E-DDC-73");
        }
    }
}
