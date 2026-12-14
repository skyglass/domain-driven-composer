package io.github.skyglass.ddc.gateway.bdd.operations.electoneleaderamongthegatewaysinstances.instanceleaderelector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.github.skyglass.ddc.gateway.operations.domain.CommittedEntry;
import io.github.skyglass.ddc.gateway.operations.domain.GroupStatus;
import io.github.skyglass.ddc.gateway.operations.domain.PeerRole;
import io.github.skyglass.ddc.gateway.operations.internal.adapter.raft.InstanceGroupPeers;
import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;

/**
 * The scenarios of {@code instance-leader-elector} ({@code uc~operations.instance-leader-elector~1}): three instances
 * of the gateway as peers of one instance group in this JVM, with the installation's certificates, each with the
 * readiness indicator and metrics a running instance has.
 */
public class InstanceLeaderElectorUseCaseAcceptanceTest {
    private static final Duration ELECTION = Duration.ofSeconds(10);
    /** Three of the longest election timeouts: a split vote takes Raft one more round. */
    private static final Duration FAILOVER = InstanceGroupPeers.ELECTION_TIMEOUT.multipliedBy(2 * 3);
    private InstanceGroupPeers peers;
    private Path directory;
    private String leader;
    private long term;
    private String follower;
    private String remaining;
    private Map<String, List<String>> before = new HashMap<>();
    private Throwable refusal;
    private boolean intruderAcknowledged;

    @After
    public void stopThePeers() {
        if (this.peers != null) {
            this.peers.release();
        }
    }

    private void threeInstances() {
        try {
            this.directory = Files.createTempDirectory("ddc-instance-group-");
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
        this.peers = InstanceGroupPeers.of(this.directory, 3, TestCertificateAuthority.instances());
        this.peers.startAll();
    }

    // [at -> scn~operations.instance-leader-elector-elects-exactly-one-leader~1]
    @When("three gateway instances start as one group with the installation's certificate")
    public void threeInstancesStart() {
        threeInstances();
    }

    @Then("exactly one of them is the leader")
    public void exactlyOneIsTheLeader() {
        this.leader = this.peers.awaitLeader(ELECTION).orElseThrow();
        assertThat(this.peers.ids().stream().filter(id -> this.peers.status(id).leads())).containsExactly(this.leader);
    }

    @Then("every instance shows the same leader and term, and the three peers, in its readiness details and its metrics")
    public void everyInstanceShowsTheLeader() {
        final long leaderTerm = this.peers.status(this.leader).term();
        for (final String id : this.peers.ids()) {
            final Health health = this.peers.health(id);
            assertThat(health.getStatus()).isEqualTo(Status.UP);
            assertThat(health.getDetails()).containsEntry("leader", this.leader).containsEntry("term", leaderTerm)
                    .containsEntry("peers", List.of("gw-1", "gw-2", "gw-3"));
            assertThat(this.peers.gauge(id, "ddc.gateway.instance-group.term")).isEqualTo((double) leaderTerm);
            assertThat(this.peers.gauge(id, "ddc.gateway.instance-group.peers")).isEqualTo(3);
            assertThat(this.peers.gauge(id, "ddc.gateway.instance-group.leader")).isEqualTo(id.equals(this.leader) ? 1
                    : 0);
        }
    }

    // [at -> scn~operations.instance-leader-elector-elects-another-leader-when-the-leader-stops~1]
    // [at -> scn~operations.instance-leader-elector-keeps-an-acknowledged-entry-when-an-instance-is-lost~1]
    // [at -> scn~operations.instance-leader-elector-reports-not-ready-without-a-leader~1]
    // [at -> scn~operations.instance-leader-elector-refuses-a-peer-without-the-installations-certificate~1]
    // [at -> scn~operations.instance-leader-elector-refuses-an-entry-larger-than-metadata~1]
    @Given("three gateway instances elected a leader")
    public void threeInstancesElectedALeader() {
        threeInstances();
        this.leader = this.peers.awaitLeader(ELECTION).orElseThrow();
        this.term = this.peers.status(this.leader).term();
        this.follower = this.peers.ids().stream().filter(id -> !id.equals(this.leader)).findFirst().orElseThrow();
    }

    @When("the leader stops")
    public void theLeaderStops() {
        this.peers.stop(this.leader);
    }

    @Then("another instance becomes the leader within three election timeouts, in a later term")
    public void anotherInstanceBecomesTheLeader() {
        final String next = this.peers.awaitLeader(FAILOVER).orElseThrow();
        assertThat(next).isNotEqualTo(this.leader);
        assertThat(this.peers.status(next).term()).isGreaterThan(this.term);
    }

    @Given("a follower proposed an entry and it was acknowledged")
    public void aFollowerProposedAnEntry() {
        assertThat(this.peers.propose(this.follower, "entry-1", bytes("object key")).join().index()).isPositive();
    }

    @Then("the remaining instances have applied the entry once")
    public void theRemainingInstancesAppliedTheEntryOnce() {
        this.peers.awaitLeader(ELECTION).orElseThrow();
        for (final String id : this.peers.ids()) {
            assertThat(InstanceGroupPeers.await(() -> this.peers.applied(id).contains("entry-1"), ELECTION)).isTrue();
            assertThat(this.peers.applied(id)).containsOnlyOnce("entry-1");
        }
    }

    @When("two of the three instances stop")
    public void twoOfTheThreeStop() {
        this.peers.ids().stream().filter(id -> !id.equals(this.follower)).toList().forEach(this.peers::stop);
        this.remaining = this.follower;
    }

    @Then("the remaining instance reports itself not ready and names the instance group")
    public void theRemainingInstanceIsNotReady() {
        assertThat(InstanceGroupPeers.await(() -> !this.peers.status(this.remaining).ready(), FAILOVER)).isTrue();
        final Health health = this.peers.health(this.remaining);
        assertThat(health.getStatus()).isEqualTo(Status.OUT_OF_SERVICE);
        assertThat(health.getDetails().get("reason")).asString().contains("instance group");
        assertThat(this.peers.gauge(this.remaining, "ddc.gateway.instance-group.ready")).isZero();
    }

    @Then("a proposal on it fails with an error code whose mitigation names the majority of the peers")
    public void aProposalFails() {
        final CompletableFuture<CommittedEntry> proposal = this.peers.propose(this.remaining, "entry-2",
                bytes("object key"));
        assertThatThrownBy(proposal::join)
                .isInstanceOf(CompletionException.class).cause().hasMessageStartingWith("E-DDC-60:")
                .hasMessageContaining("majority of the peers");
        assertThat(this.peers.ratisErrors()).anySatisfy(error -> assertThat(error).contains("Failed"));
    }

    // [at -> scn~operations.instance-leader-elector-restores-its-state-after-a-restart~1]
    @Given("three gateway instances applied five entries and took a snapshot after the third")
    public void fiveEntriesWithASnapshot() {
        threeInstancesElectedALeader();
        propose(1, 3);
        awaitApplied(3);
        this.peers.ids().forEach(this.peers::snapshot);
        propose(4, 5);
        awaitApplied(5);
    }

    @When("every instance restarts")
    public void everyInstanceRestarts() {
        this.peers.ids().forEach(id -> this.before.put(id, this.peers.applied(id)));
        this.peers.close();
        this.peers.startAll();
    }

    @Then("every instance's applied state equals the state before the restart")
    public void theAppliedStateIsRestored() {
        this.peers.awaitLeader(ELECTION).orElseThrow();
        for (final String id : this.peers.ids()) {
            assertThat(InstanceGroupPeers.await(() -> this.peers.applied(id).equals(this.before.get(id)), ELECTION))
                    .as("the applied state of %s", id).isTrue();
        }
    }

    // [at -> scn~operations.instance-leader-elector-lets-a-peer-without-storage-catch-up-before-it-votes~1]
    @Given("three gateway instances applied five entries")
    public void fiveEntries() {
        threeInstancesElectedALeader();
        propose(1, 5);
        awaitApplied(5);
    }

    @When("a follower loses its storage and starts again")
    public void aFollowerLosesItsStorage() {
        this.peers.stop(this.follower);
        this.peers.wipe(this.follower);
        this.peers.start(this.follower);
    }

    @Then("it rejoins as a listener, applies the five entries, and only then becomes a follower that votes")
    public void itRejoinsAsAListener() {
        assertThat(this.peers.rejoinedAsListener(this.follower)).isTrue();
        assertThat(InstanceGroupPeers.await(() -> this.peers.applied(this.follower).size() == 5, ELECTION)).isTrue();
        assertThat(InstanceGroupPeers.await(() -> this.peers.status(this.follower).role() == PeerRole.FOLLOWER,
                ELECTION)).isTrue();
        assertThat(this.peers.status(this.leader).peers()).containsExactly("gw-1", "gw-2", "gw-3");
        assertThat(this.peers.applied(this.follower)).containsExactly("entry-1", "entry-2", "entry-3", "entry-4",
                "entry-5");
    }

    @When("a process with another certificate tries to join the group and read its entries")
    public void aForeignProcessTriesToJoin() {
        this.intruderAcknowledged = this.peers.intrude(TestCertificateAuthority.shared(),
                TestCertificateAuthority.instances());
    }

    @Then("its connection is refused and the group still has three peers")
    public void itsConnectionIsRefused() {
        assertThat(this.intruderAcknowledged).isFalse();
        final GroupStatus status = this.peers.status(this.leader);
        assertThat(status.peers()).containsExactly("gw-1", "gw-2", "gw-3");
        assertThat(this.peers.ids()).allSatisfy(id -> assertThat(this.peers.applied(id)).isEmpty());
    }

    @When("an instance proposes an entry of 65 KiB")
    public void anInstanceProposesALargeEntry() {
        try {
            this.peers.propose(this.follower, "too-large", new byte[65 * 1024]);
        } catch (final IllegalArgumentException exception) {
            this.refusal = exception;
        }
    }

    @Then("the proposal is refused with an error code whose mitigation says to keep the data in object storage")
    public void theProposalIsRefused() {
        assertThat(this.refusal).hasMessageStartingWith("E-DDC-59:").hasMessageContaining("object storage");
    }

    @Then("no instance applied it")
    public void noInstanceAppliedIt() {
        assertThat(this.peers.ids()).allSatisfy(id -> assertThat(this.peers.applied(id)).isEmpty());
    }

    // [at -> scn~operations.instance-leader-elector-runs-a-single-peer-alone~1]
    @Given("one gateway instance is configured without peers")
    public void oneInstanceWithoutPeers() throws IOException {
        this.directory = Files.createTempDirectory("ddc-instance-group-");
        this.peers = InstanceGroupPeers.alone(this.directory);
    }

    @When("it starts")
    public void itStarts() {
        this.peers.startAll();
    }

    @Then("it is the leader of its own group and reports itself ready")
    public void itIsTheLeaderOfItsOwnGroup() {
        assertThat(this.peers.awaitLeader(ELECTION)).contains("gw-1");
        assertThat(this.peers.health("gw-1").getStatus()).isEqualTo(Status.UP);
        assertThat(this.peers.status("gw-1").peers()).containsExactly("gw-1");
    }

    private void propose(final int first, final int last) {
        for (int number = first; number <= last; ++number) {
            this.peers.propose(this.follower, "entry-" + number, bytes("object key " + number)).join();
        }
    }

    private void awaitApplied(final int count) {
        for (final String id : this.peers.ids()) {
            assertThat(InstanceGroupPeers.await(() -> this.peers.applied(id).size() == count, ELECTION)).isTrue();
        }
    }

    private static byte[] bytes(final String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
