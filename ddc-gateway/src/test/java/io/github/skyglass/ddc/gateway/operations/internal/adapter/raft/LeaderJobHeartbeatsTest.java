package io.github.skyglass.ddc.gateway.operations.internal.adapter.raft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.gateway.operations.domain.GroupEntry;

/** A leader job's committed heartbeat keeps its latest success, also across a snapshot. */
class LeaderJobHeartbeatsTest {
    private static final Instant FIRST = Instant.parse("2026-12-13T10:00:00.123456Z");
    private static final Instant LATER = FIRST.plusSeconds(60);

    // [utest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Test
    void keepsTheLatestSuccessOfEachJobAndRestoresItFromASnapshot() {
        final LeaderJobHeartbeats heartbeats = new LeaderJobHeartbeats();
        heartbeats.apply(1, LeaderJobHeartbeats.entry("purge", LATER));
        heartbeats.apply(2, LeaderJobHeartbeats.entry("purge", FIRST));
        heartbeats.apply(3, LeaderJobHeartbeats.entry("sweep", FIRST));
        assertThat(heartbeats.kind()).isEqualTo(LeaderJobHeartbeats.KIND);
        assertThat(heartbeats.lastSuccess("purge")).contains(LATER);
        assertThat(heartbeats.lastSuccess("other")).isEmpty();
        final LeaderJobHeartbeats restored = new LeaderJobHeartbeats();
        restored.restore(heartbeats.snapshot());
        assertThat(restored.lastSuccess("purge")).contains(LATER);
        assertThat(restored.lastSuccess("sweep")).contains(FIRST);
    }

    @Test
    void givesEachHeartbeatItsOwnIdempotencyKey() {
        assertThat(LeaderJobHeartbeats.entry("purge", FIRST).idempotencyKey())
                .isNotEqualTo(LeaderJobHeartbeats.entry("purge", LATER).idempotencyKey());
    }

    @Test
    void refusesATruncatedHeartbeatOrSnapshot() {
        final LeaderJobHeartbeats heartbeats = new LeaderJobHeartbeats();
        final GroupEntry truncated = new GroupEntry(LeaderJobHeartbeats.KIND, "key", new byte[] { 0, 5 });
        final byte[] trailing = { 0, 0, 0, 0, 1 };
        assertThatThrownBy(() -> heartbeats.apply(1, truncated)).hasMessageStartingWith("E-GW-72");
        assertThatThrownBy(() -> heartbeats.restore(trailing)).hasMessageStartingWith("E-GW-72");
        assertThatThrownBy(() -> heartbeats.restore(new byte[] { 0, 0, 0, 2 })).hasMessageStartingWith("E-GW-72");
    }
}
