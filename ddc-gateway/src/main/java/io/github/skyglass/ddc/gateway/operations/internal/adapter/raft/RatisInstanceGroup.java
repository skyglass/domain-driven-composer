package io.github.skyglass.ddc.gateway.operations.internal.adapter.raft;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;

import org.apache.ratis.RaftConfigKeys;
import org.apache.ratis.client.RaftClient;
import org.apache.ratis.client.RaftClientConfigKeys;
import org.apache.ratis.conf.Parameters;
import org.apache.ratis.conf.RaftProperties;
import org.apache.ratis.grpc.GrpcConfigKeys;
import org.apache.ratis.grpc.GrpcTlsConfig;
import org.apache.ratis.proto.RaftProtos.RaftPeerRole;
import org.apache.ratis.protocol.Message;
import org.apache.ratis.protocol.RaftClientReply;
import org.apache.ratis.protocol.RaftGroup;
import org.apache.ratis.protocol.RaftGroupId;
import org.apache.ratis.protocol.RaftPeer;
import org.apache.ratis.protocol.RaftPeerId;
import org.apache.ratis.retry.RetryPolicies;
import org.apache.ratis.retry.RetryPolicy;
import org.apache.ratis.rpc.SupportedRpcType;
import org.apache.ratis.server.DivisionInfo;
import org.apache.ratis.server.RaftConfiguration;
import org.apache.ratis.server.RaftServer;
import org.apache.ratis.server.RaftServerConfigKeys;
import org.apache.ratis.server.storage.RaftStorage;
import org.apache.ratis.thirdparty.com.google.protobuf.ByteString;
import org.apache.ratis.util.ExitUtils;
import org.apache.ratis.util.TimeDuration;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;

import io.github.skyglass.ddc.errors.ErrorMessage;
import io.github.skyglass.ddc.gateway.operations.application.port.EntryApplier;
import io.github.skyglass.ddc.gateway.operations.application.port.InstanceGroup;
import io.github.skyglass.ddc.gateway.operations.domain.CommittedEntry;
import io.github.skyglass.ddc.gateway.operations.domain.GroupEntry;
import io.github.skyglass.ddc.gateway.operations.domain.GroupStatus;
import io.github.skyglass.ddc.gateway.operations.domain.PeerRole;

/**
 * The instance group on Apache Ratis, embedded in each instance (ADR-196): one Raft group over every instance of the
 * installation, with gRPC and mutual TLS between the peers. A peer whose storage is gone while the group runs rejoins
 * as a listener and votes again only after it caught up.
 */
@SecondaryAdapter
public final class RatisInstanceGroup implements InstanceGroup, AutoCloseable {
    /** The one group of the installation's instances. */
    static final RaftGroupId GROUP_ID = RaftGroupId
            .valueOf(UUID.nameUUIDFromBytes("ddc-instance-group".getBytes(StandardCharsets.US_ASCII)));
    private static final Logger LOG = System.getLogger(RatisInstanceGroup.class.getName());
    private static final int REJOIN_ATTEMPTS = 10;
    private static final Duration REJOIN_PAUSE = Duration.ofMillis(300);

    private final InstanceGroupSettings settings;
    private final InstanceGroupStateMachine stateMachine;
    private final RaftPeerId id;
    private RaftProperties properties;
    private Parameters parameters;
    private RaftServer server;
    private RaftClient client;
    private final Executor executor;
    private volatile boolean closed;
    private boolean rejoined;

    /**
     * @param settings how this instance takes part
     * @param appliers the appliers of the committed entries, one per kind
     * @param executor the shared executor of ADR-55, which promotes a rejoined listener once it caught up
     */
    public RatisInstanceGroup(final InstanceGroupSettings settings, final List<EntryApplier> appliers,
            final Executor executor) {
        this.settings = settings;
        this.executor = executor;
        this.stateMachine = new InstanceGroupStateMachine(appliers);
        this.id = RaftPeerId.valueOf(settings.instanceId());
    }

    /**
     * Starts this instance's peer; it does not wait for a leader, which readiness reports.
     *
     * @return this group
     * @throws IllegalStateException with {@code E-DDC-63} when the peer cannot start
     */
    // [impl -> dsn~raft-groups-coordinate-the-gateway~1]
    public RatisInstanceGroup start() {
        this.properties = properties();
        this.parameters = parameters();
        final Path storage = this.settings.directory().resolve("raft");
        final boolean existing = Files.isDirectory(storage.resolve(GROUP_ID.getUuid().toString()));
        // Ratis ends the JVM on a fatal error; it throws instead, so a failed start fails the instance's start.
        ExitUtils.disableSystemExit();
        try {
            final long rejoinedAt = existing || this.settings.alone() ? -1 : leaveAsListener();
            this.server = RaftServer.newBuilder().setServerId(this.id)
                    .setGroup(RaftGroup.valueOf(GROUP_ID, peers(rejoinedAt >= 0))).setStateMachine(this.stateMachine)
                    .setProperties(this.properties).setParameters(this.parameters)
                    .setOption(existing ? RaftStorage.StartupOption.RECOVER : RaftStorage.StartupOption.FORMAT)
                    .build();
            this.server.start();
            this.client = client(clientPeers());
            if (rejoinedAt >= 0) {
                this.rejoined = true;
                this.executor.execute(() -> promote(rejoinedAt));
            }
            return this;
        } catch (final IOException | ExitUtils.ExitException exception) {
            ExitUtils.clear();
            throw new IllegalStateException(ErrorMessage.error("E-DDC-63")
                    .message("This instance's peer of the instance group cannot start on {{host}}:{{port}} in "
                            + "{{directory}}: {{cause}}.", this.settings.host(), this.settings.port(),
                            this.settings.directory(), exception.getMessage())
                    .mitigation("Check that the port is free and the directory ddc.gateway.instance-group.directory "
                            + "is writable.")
                    .toString(), exception);
        }
    }

    private RaftProperties properties() {
        final RaftProperties raft = new RaftProperties();
        RaftConfigKeys.Rpc.setType(raft, SupportedRpcType.GRPC);
        GrpcConfigKeys.Server.setHost(raft, this.settings.host());
        GrpcConfigKeys.Server.setPort(raft, this.settings.port());
        RaftServerConfigKeys.setStorageDir(raft, List.of(this.settings.directory().resolve("raft").toFile()));
        final TimeDuration minimum = millis(this.settings.electionTimeout());
        RaftServerConfigKeys.Rpc.setTimeoutMin(raft, minimum);
        RaftServerConfigKeys.Rpc.setTimeoutMax(raft, minimum.multiply(2));
        RaftServerConfigKeys.Rpc.setFirstElectionTimeoutMin(raft, minimum);
        RaftServerConfigKeys.Rpc.setFirstElectionTimeoutMax(raft, minimum.multiply(2));
        RaftServerConfigKeys.LeaderElection.setPreVote(raft, true);
        RaftServerConfigKeys.Snapshot.setAutoTriggerEnabled(raft, true);
        RaftServerConfigKeys.Snapshot.setAutoTriggerThreshold(raft, this.settings.snapshotEntries());
        RaftServerConfigKeys.Snapshot.setRetentionFileNum(raft, 2);
        RaftClientConfigKeys.Rpc.setRequestTimeout(raft, millis(this.settings.requestTimeout()));
        return raft;
    }

    // [impl -> dsn~raft-groups-coordinate-the-gateway~1]
    private Parameters parameters() {
        final Parameters ratis = new Parameters();
        if (this.settings.tls() != null) {
            final GrpcTlsConfig tls = new GrpcTlsConfig(this.settings.tls().keys(), this.settings.tls().trust(), true);
            GrpcConfigKeys.Server.setTlsConf(ratis, tls);
            GrpcConfigKeys.Client.setTlsConf(ratis, tls);
            GrpcConfigKeys.Admin.setTlsConf(ratis, tls);
        }
        return ratis;
    }

    private static TimeDuration millis(final Duration duration) {
        return TimeDuration.valueOf(duration.toMillis(), TimeUnit.MILLISECONDS);
    }

    private List<RaftPeer> peers(final boolean asListener) {
        if (this.settings.alone()) {
            return List.of(RaftPeer.newBuilder().setId(this.id).setAddress(this.settings.host() + ":"
                    + this.settings.port()).build());
        }
        final List<RaftPeer> peers = new ArrayList<>();
        for (final InstanceGroupSettings.Peer peer : this.settings.peers()) {
            final RaftPeer.Builder builder = RaftPeer.newBuilder().setId(peer.id()).setAddress(peer.address());
            if (asListener && peer.id().equals(this.settings.instanceId())) {
                builder.setStartupRole(RaftPeerRole.LISTENER);
            }
            peers.add(builder.build());
        }
        return peers;
    }

    private List<RaftPeer> clientPeers() {
        if (this.settings.alone()) {
            return List.of(RaftPeer.newBuilder().setId(this.id)
                    .setAddress(this.settings.host() + ":" + this.server.getServerRpc().getInetSocketAddress().getPort())
                    .build());
        }
        return peers(false);
    }

    private RaftClient client(final List<RaftPeer> peers) {
        return client(peers, RetryPolicies.retryUpToMaximumCountWithFixedSleep(3, millis(Duration.ofMillis(100))));
    }

    private RaftClient client(final List<RaftPeer> peers, final RetryPolicy retries) {
        return RaftClient.newBuilder().setProperties(this.properties).setParameters(this.parameters)
                .setRaftGroup(RaftGroup.valueOf(GROUP_ID, peers)).setRetryPolicy(retries).build();
    }

    /**
     * A peer without storage asks a running group to keep it as a listener, so that it cannot vote with an empty log.
     *
     * @return the index of that configuration change, or -1 when no group runs and this peer starts a new one
     */
    private long leaveAsListener() throws IOException {
        final List<RaftPeer> others = peers(false).stream().filter(peer -> !peer.getId().equals(this.id)).toList();
        final RaftPeer self = peers(true).stream().filter(peer -> peer.getId().equals(this.id)).findFirst()
                .orElseThrow();
        try (RaftClient running = client(others, RetryPolicies.retryUpToMaximumCountWithFixedSleep(REJOIN_ATTEMPTS,
                millis(REJOIN_PAUSE)))) {
            final RaftClientReply reply = running.admin().setConfiguration(others, List.of(self));
            if (reply.isSuccess()) {
                LOG.log(Level.INFO, "Peer {0} has no storage and rejoins the running instance group as a listener.",
                        this.id);
                return reply.getLogIndex();
            }
        } catch (final IOException | RuntimeException exception) {
            LOG.log(Level.INFO, "No instance group runs for peer {0} to rejoin; it starts with the configured peers: {1}",
                    this.id, exception.getMessage());
        }
        return -1;
    }

    private void promote(final long rejoinedAt) {
        try {
            while (division().getInfo().getLastAppliedIndex() < rejoinedAt
                    || division().getInfo().getLeaderId() == null) {
                LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(50));
                if (this.closed) {
                    return;
                }
            }
            final RaftClientReply reply = this.client.admin().setConfiguration(peers(false));
            LOG.log(Level.INFO, "Peer {0} caught up and votes again: {1}", this.id, reply.isSuccess());
        } catch (final IOException exception) {
            LOG.log(Level.WARNING, "Peer {0} could not become a voting peer again: {1}", this.id, exception.getMessage());
        }
    }

    // [impl -> dsn~raft-groups-coordinate-the-gateway~1]
    @Override
    public CompletableFuture<CommittedEntry> propose(final GroupEntry entry) {
        return this.client.async().send(Message.valueOf(ByteString.copyFrom(EntryCodec.encode(entry))))
                .thenApply(reply -> {
                    if (!reply.isSuccess()) {
                        throw new CompletionException(unacknowledged(entry, reply.getException()));
                    }
                    return new CommittedEntry(reply.getLogIndex(),
                            EntryCodec.committedTerm(reply.getMessage().getContent().toByteArray()));
                }).exceptionallyCompose(failure -> CompletableFuture.failedFuture(
                        failure instanceof CompletionException completion
                                && completion.getCause() instanceof IllegalStateException refusal ? refusal
                                        : unacknowledged(entry, failure)));
    }

    private IllegalStateException unacknowledged(final GroupEntry entry, final Throwable cause) {
        return new IllegalStateException(ErrorMessage.error("E-DDC-60")
                .message("No majority of the instance group acknowledged entry {{key}} of kind {{kind}}: {{cause}}.",
                        entry.idempotencyKey(), entry.kind(), cause == null ? "unknown" : cause.getMessage())
                .mitigation("Start enough instances that a majority of the peers in "
                        + "ddc.gateway.instance-group.peers runs, then propose again with the same idempotency key.")
                .toString(), cause);
    }

    @Override
    public GroupStatus status() {
        try {
            final RaftServer.Division division = division();
            final DivisionInfo info = division.getInfo();
            if (!info.isAlive()) {
                return stopped();
            }
            final RaftPeerId leader = info.getLeaderId();
            final RaftConfiguration conf = division.getRaftConf();
            final List<String> peers = new ArrayList<>();
            conf.getCurrentPeers(RaftPeerRole.FOLLOWER).forEach(peer -> peers.add(peer.getId().toString()));
            conf.getCurrentPeers(RaftPeerRole.LISTENER).forEach(peer -> peers.add(peer.getId().toString()));
            return new GroupStatus(this.settings.instanceId(), leader == null ? null : leader.toString(),
                    info.getCurrentTerm(), peers.stream().sorted().toList(), role(info.getCurrentRole()));
        } catch (final IOException | RuntimeException _) {
            return stopped();
        }
    }

    private GroupStatus stopped() {
        return new GroupStatus(this.settings.instanceId(), null, 0, List.of(), PeerRole.STOPPED);
    }

    private static PeerRole role(final RaftPeerRole role) {
        return switch (role) {
        case LEADER -> PeerRole.LEADER;
        case FOLLOWER -> PeerRole.FOLLOWER;
        case CANDIDATE -> PeerRole.CANDIDATE;
        case LISTENER -> PeerRole.LISTENER;
        default -> PeerRole.STOPPED;
        };
    }

    private RaftServer.Division division() throws IOException {
        if (this.server == null) {
            throw new IOException("not started");
        }
        return this.server.getDivision(GROUP_ID);
    }

    /**
     * Takes a snapshot of every applier on this peer now, as the automatic trigger does after
     * {@code snapshot-entries} entries.
     *
     * @return the index the snapshot covers
     */
    long snapshot() {
        try {
            return this.stateMachine.takeSnapshot();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** @return whether this peer started without storage and rejoined a running group as a listener */
    boolean rejoinedAsListener() {
        return this.rejoined;
    }

    /** @return the index of the last entry this peer applied */
    long appliedIndex() {
        try {
            return division().getInfo().getLastAppliedIndex();
        } catch (final IOException _) {
            return -1;
        }
    }

    /**
     * Transfers the leadership to another current peer, because a leader-only job of this instance keeps failing
     * locally (ADR-196); the other peers then elect among themselves if the transfer does not complete.
     *
     * @return whether another peer leads now; false when there is no other peer or the transfer failed
     */
    // [impl -> dsn~raft-groups-coordinate-the-gateway~1]
    public boolean transferLeadership() {
        final GroupStatus status = status();
        final String self = this.settings.instanceId();
        final Optional<String> next = status.peers().stream().filter(peer -> !peer.equals(self)).findFirst();
        if (status.role() != PeerRole.LEADER || next.isEmpty()) {
            return false;
        }
        try {
            return this.client.admin().transferLeadership(RaftPeerId.valueOf(next.get()),
                    this.settings.requestTimeout().toMillis()).isSuccess();
        } catch (final IOException _) {
            return false;
        }
    }

    /** @param observer told at once, and at every change, whether this peer leads */
    public void observeLeadership(final Consumer<Boolean> observer) {
        this.stateMachine.observeLeadership(observer);
    }

    @Override
    public void close() throws IOException {
        this.closed = true;
        this.stateMachine.leadershipEnded();
        if (this.client != null) {
            this.client.close();
        }
        if (this.server != null) {
            this.server.close();
        }
    }
}
