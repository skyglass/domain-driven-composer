package net.skycomposer.sgc.gateway.operations.internal.adapter.raft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.skycomposer.sgc.gateway.operations.domain.CommittedEntry;
import net.skycomposer.sgc.gateway.operations.domain.GroupEntry;
import net.skycomposer.sgc.gateway.operations.domain.PeerRole;
import net.skycomposer.sgc.testsupport.TestCertificateAuthority;

/** One instance alone, which starts within a second: its life cycle, its snapshot, and its refusals. */
class RatisInstanceGroupTest {
    private static final Duration WAIT = Duration.ofSeconds(10);

    private static InstanceGroupSettings alone(final Path directory, final int port) {
        return new InstanceGroupSettings("gw-1", List.of(), "127.0.0.1", port, directory, Duration.ofMillis(300),
                Duration.ofSeconds(1), 10_000, null);
    }

    // [utest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Test
    void restoresItsStateFromTheSnapshotAndTheEntriesAfterIt(@TempDir final Path directory) {
        final List<String> before;
        try (InstanceGroupPeers peers = InstanceGroupPeers.alone(directory)) {
            peers.startAll();
            assertThat(peers.awaitLeader(WAIT)).contains("gw-1");
            for (int number = 1; number <= 5; ++number) {
                peers.propose("gw-1", "entry-" + number, bytes(number)).join();
                if (number == 3) {
                    peers.snapshot("gw-1");
                }
            }
            before = peers.applied("gw-1");
        }
        try (InstanceGroupPeers peers = InstanceGroupPeers.alone(directory)) {
            peers.startAll();
            assertThat(peers.awaitLeader(WAIT)).contains("gw-1");
            assertThat(InstanceGroupPeers.await(() -> peers.applied("gw-1").equals(before), WAIT)).isTrue();
            assertThat(before).containsExactly("entry-1", "entry-2", "entry-3", "entry-4", "entry-5");
        }
    }

    @Test
    void aPeerThatLostItsStorageRejoinsAsAListenerAndCatchesUp(@TempDir final Path directory) {
        try (InstanceGroupPeers peers = InstanceGroupPeers.of(directory, 3,
                TestCertificateAuthority.instances())) {
            peers.startAll();
            final String leader = peers.awaitLeader(WAIT).orElseThrow();
            final String lost = peers.ids().stream().filter(id -> !id.equals(leader)).findFirst().orElseThrow();
            peers.propose(leader, "before-the-loss", bytes(1)).join();
            peers.stop(lost);
            peers.wipe(lost);
            peers.start(lost);
            assertThat(peers.rejoinedAsListener(lost)).isTrue();
            assertThat(InstanceGroupPeers.await(() -> peers.applied(lost).contains("before-the-loss"),
                    InstanceGroupPeers.REJOIN_TIMEOUT)).isTrue();
            assertThat(InstanceGroupPeers.await(() -> peers.status(leader).peers().size() == 3
                    && peers.status(lost).role() != PeerRole.LISTENER, InstanceGroupPeers.REJOIN_TIMEOUT)).isTrue();
        }
    }

    @Test
    void retriesARejoinStepAfterItsFailuresUntilItSucceeds() {
        final java.util.ArrayList<String> failures = new java.util.ArrayList<>();
        final int[] attempts = { 0 };

        assertThat(RatisInstanceGroup.retry(() -> false, () -> switch (++attempts[0]) {
            case 1 -> throw new IOException("no leader yet");
            case 2 -> throw new IllegalStateException("reconfiguration in progress");
            case 3 -> false;
            default -> true;
        }, failures::add, Duration.ZERO)).isTrue();
        assertThat(attempts[0]).isEqualTo(4);
        assertThat(failures).containsExactly("no leader yet", "reconfiguration in progress");
    }

    @Test
    void takesARefusedConfigurationChangeAsTheRejoinStepsFailure() throws IOException {
        final org.apache.ratis.protocol.ClientId client = org.apache.ratis.protocol.ClientId.randomId();
        final org.apache.ratis.protocol.RaftPeerId server = org.apache.ratis.protocol.RaftPeerId.valueOf("gw-1");
        final org.apache.ratis.protocol.RaftGroupId group = org.apache.ratis.protocol.RaftGroupId.randomId();
        final org.apache.ratis.protocol.RaftClientReply accepted = org.apache.ratis.protocol.RaftClientReply
                .newBuilder().setClientId(client).setServerId(server).setGroupId(group).setSuccess(true).build();
        final org.apache.ratis.protocol.RaftClientReply refused = org.apache.ratis.protocol.RaftClientReply
                .newBuilder().setClientId(client).setServerId(server).setGroupId(group).setSuccess(false)
                .setException(new org.apache.ratis.protocol.exceptions.StateMachineException(
                        "a change is in progress"))
                .build();

        assertThat(RatisInstanceGroup.changed(accepted)).isTrue();
        assertThatThrownBy(() -> RatisInstanceGroup.changed(refused)).isInstanceOf(IOException.class)
                .hasMessageContaining("a change is in progress");
    }

    @Test
    void stopsRetryingARejoinStepOnceThePeerStopped() {
        final int[] attempts = { 0 };

        assertThat(RatisInstanceGroup.retry(() -> attempts[0] >= 2, () -> {
            ++attempts[0];
            throw new IOException("the group is gone");
        }, failure -> { }, Duration.ZERO)).isFalse();
        assertThat(attempts[0]).isEqualTo(2);
    }

    // [utest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Test
    void transfersNoLeadershipWithoutAnotherPeer(@TempDir final Path directory) {
        try (InstanceGroupPeers peers = InstanceGroupPeers.alone(directory).with(LeaderJobHeartbeats::new)) {
            peers.startAll();
            peers.awaitLeader(WAIT).orElseThrow();
            assertThat(peers.leaderElection("gw-1").transferLeadership()).isFalse();
            assertThat(peers.status("gw-1").role()).isEqualTo(PeerRole.LEADER);
        }
    }

    @Test
    void transfersTheLeadershipToAnotherPeerOfThreeAndOnlyFromTheLeader(@TempDir final Path directory) {
        try (InstanceGroupPeers peers = InstanceGroupPeers.of(directory, 3, TestCertificateAuthority.instances())
                .with(LeaderJobHeartbeats::new)) {
            peers.startAll();
            final String leader = peers.awaitLeader(WAIT).orElseThrow();
            final String follower = peers.ids().stream().filter(id -> !id.equals(leader)).findFirst().orElseThrow();

            assertThat(peers.leaderElection(follower).transferLeadership()).isFalse();
            assertThat(peers.leaderElection(leader).transferLeadership()).isTrue();
            assertThat(InstanceGroupPeers.await(() -> peers.awaitLeader(WAIT).filter(id -> !id.equals(leader))
                    .isPresent(), WAIT)).isTrue();
        }
    }

    @Test
    void appliesAResentProposalOnce(@TempDir final Path directory) {
        try (InstanceGroupPeers peers = InstanceGroupPeers.alone(directory)) {
            peers.startAll();
            peers.awaitLeader(WAIT).orElseThrow();
            final long first = peers.propose("gw-1", "same-key", bytes(1)).join().index();
            final long second = peers.propose("gw-1", "same-key", bytes(1)).join().index();
            assertThat(second).isGreaterThan(first);
            assertThat(peers.applied("gw-1")).containsExactly("same-key");
        }
    }

    @Test
    void reportsItselfStoppedBeforeItStartsAndAfterItCloses(@TempDir final Path directory) throws IOException {
        final RatisInstanceGroup group = new RatisInstanceGroup(alone(directory, 0), List.of(), Runnable::run);
        assertThat(group.status().role()).isEqualTo(PeerRole.STOPPED);
        assertThat(group.appliedIndex()).isEqualTo(-1);
        group.start();
        assertThat(InstanceGroupPeers.await(() -> group.status().leads(), WAIT)).isTrue();
        assertThat(InstanceGroupPeers.await(() -> group.appliedIndex() >= 0, WAIT)).isTrue();
        assertThat(group.rejoinedAsListener()).isFalse();
        group.close();
        assertThat(group.status().role()).isEqualTo(PeerRole.STOPPED);
        assertThat(group.status().ready()).isFalse();
    }

    @Test
    void failsAProposalAfterItClosed(@TempDir final Path directory) throws IOException {
        final RatisInstanceGroup group = new RatisInstanceGroup(alone(directory, 0), List.of(), Runnable::run).start();
        group.close();
        final CompletableFuture<CommittedEntry> proposal = group.propose(new GroupEntry("kind", "late", bytes(1)));
        assertThatThrownBy(proposal::join)
                .isInstanceOf(CompletionException.class).cause().hasMessageStartingWith("E-SGC-60:")
                .hasMessageContaining("late");
    }

    @Test
    void refusesToStartOnAPortInUse(@TempDir final Path directory) throws IOException {
        try (ServerSocket taken = new ServerSocket(0)) {
            final RatisInstanceGroup group = new RatisInstanceGroup(alone(directory, taken.getLocalPort()), List.of(),
                    Runnable::run);
            assertThatThrownBy(group::start).isInstanceOf(IllegalStateException.class)
                    .hasMessageStartingWith("E-SGC-63:").hasMessageContaining(String.valueOf(taken.getLocalPort()));
            group.close();
        }
    }

    private static byte[] bytes(final int number) {
        return ("object key " + number).getBytes(StandardCharsets.UTF_8);
    }
}
