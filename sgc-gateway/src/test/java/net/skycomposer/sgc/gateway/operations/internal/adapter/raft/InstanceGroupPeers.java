package net.skycomposer.sgc.gateway.operations.internal.adapter.raft;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.stream.Stream;

import javax.net.ssl.KeyManager;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.health.contributor.Health;

import net.skycomposer.sgc.gateway.ProtocolTls;
import net.skycomposer.sgc.gateway.Secret;
import net.skycomposer.sgc.gateway.TrustedCertificates;
import net.skycomposer.sgc.gateway.operations.application.port.EntryApplier;
import net.skycomposer.sgc.gateway.operations.application.service.InstanceLeaderElectorUseCase;
import net.skycomposer.sgc.gateway.operations.domain.CommittedEntry;
import net.skycomposer.sgc.gateway.operations.domain.GroupEntry;
import net.skycomposer.sgc.gateway.operations.domain.GroupStatus;
import net.skycomposer.sgc.testsupport.CapturedLog;
import net.skycomposer.sgc.testsupport.TestCertificateAuthority;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 * The gateway's instances as peers of one instance group, in this JVM, each with its own directory, port, applier,
 * readiness indicator, and metrics, as a running instance has them (ADR-196).
 */
public final class InstanceGroupPeers implements AutoCloseable {
    /** The kind of entries the peers' appliers apply. */
    public static final String KIND = "recorded-keys";
    /** The shortest election timeout of the peers; the longest is twice as long. */
    public static final Duration ELECTION_TIMEOUT = Duration.ofMillis(500);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(2);
    /**
     * How long a peer that lost its storage takes at most to rejoin and catch up: an election at its longest (twice
     * the election timeout) and one request to rejoin (one request timeout); two rounds of both leave room for a loaded
     * machine.
     */
    public static final Duration REJOIN_TIMEOUT = ELECTION_TIMEOUT.multipliedBy(2).plus(REQUEST_TIMEOUT).multipliedBy(2);
    /** Stands in for the gateway's shared executor (ADR-55). */
    private static final Executor EXECUTOR = task -> Thread.ofVirtual().start(task);

    private final Path directory;
    private final List<InstanceGroupSettings.Peer> peers;
    private final InstanceGroupSettings.Tls tls;
    private final Map<String, Running> running = new LinkedHashMap<>();
    private Supplier<EntryApplier> extra = () -> null;
    private Supplier<List<EntryApplier>> more = List::of;
    private final CapturedLog ratis = CapturedLog.of("org.apache.ratis");

    private InstanceGroupPeers(final Path directory, final List<InstanceGroupSettings.Peer> peers,
            final InstanceGroupSettings.Tls tls) {
        this.directory = directory;
        this.peers = peers;
        this.tls = tls;
    }

    /**
     * Ratis's errors while these peers run: the scenarios that stop or refuse peers expect them, so they are captured
     * here and asserted instead of printed.
     *
     * @return the messages Ratis logged as errors
     */
    public List<String> ratisErrors() {
        return this.ratis.errors();
    }

    /**
     * @param directory where the peers keep their storage
     * @param count     how many peers
     * @param authority the installation's certificate authority, which every peer's certificate comes from
     * @return the peers, not yet started
     */
    public static InstanceGroupPeers of(final Path directory, final int count, final TestCertificateAuthority authority) {
        final List<InstanceGroupSettings.Peer> peers = new ArrayList<>();
        for (int number = 1; number <= count; ++number) {
            peers.add(new InstanceGroupSettings.Peer("gw-" + number, "localhost", freePort()));
        }
        return new InstanceGroupPeers(directory, peers, tls(authority, authority));
    }

    /**
     * @param applier makes, for every start of a peer, one more applier beside the recording one
     * @return these peers
     */
    public InstanceGroupPeers with(final Supplier<EntryApplier> applier) {
        this.extra = applier;
        return this;
    }

    /**
     * @param appliers makes the further appliers of each started peer, after the one of {@link #with(Supplier)}
     * @return these peers
     */
    public InstanceGroupPeers alsoWith(final Supplier<List<EntryApplier>> appliers) {
        this.more = appliers;
        return this;
    }

    /**
     * @param directory where the instance keeps its storage
     * @return one instance without peers, as in development
     */
    public static InstanceGroupPeers alone(final Path directory) {
        return new InstanceGroupPeers(directory, List.of(new InstanceGroupSettings.Peer("gw-1", "127.0.0.1", 0)), null);
    }

    /**
     * @param own     the authority of the certificate a peer presents
     * @param trusted the authority whose certificates it trusts
     * @return the TLS material
     */
    static InstanceGroupSettings.Tls tls(final TestCertificateAuthority own, final TestCertificateAuthority trusted) {
        try {
            final KeyManager[] keys = ProtocolTls.keyManagers(
                    Secret.of(Base64.getMimeEncoder().encodeToString(Files.readAllBytes(own.serverKeystore()))),
                    Secret.of(own.keystorePassword()));
            final TrustManager[] trust = TrustedCertificates.trustManagers(
                    Secret.of(Files.readString(trusted.caCertificate())), "the test's trusted certificates");
            return new InstanceGroupSettings.Tls(keys[0], Stream.of(trust)
                    .filter(X509TrustManager.class::isInstance).findFirst().orElseThrow());
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** Starts every peer that is not running, at once, as instances of an installation start. */
    public void startAll() {
        final List<CompletableFuture<Void>> starts = new ArrayList<>();
        for (final InstanceGroupSettings.Peer peer : this.peers) {
            if (!this.running.containsKey(peer.id())) {
                starts.add(CompletableFuture.runAsync(() -> start(peer.id())));
            }
        }
        starts.forEach(CompletableFuture::join);
    }

    /** @param id the peer to start, with a fresh applier, as a restarted process has one */
    public void start(final String id) {
        final InstanceGroupSettings.Peer peer = peer(id);
        final InstanceGroupSettings settings = new InstanceGroupSettings(id, this.peers.size() > 1 ? this.peers
                : List.of(), peer.host(), peer.port(), this.directory.resolve(id), ELECTION_TIMEOUT, REQUEST_TIMEOUT,
                10_000, this.tls);
        final RecordingApplier applier = new RecordingApplier();
        final EntryApplier other = this.extra.get();
        final List<EntryApplier> appliers = new java.util.ArrayList<>(List.of(applier));
        if (other != null) {
            appliers.add(other);
        }
        appliers.addAll(this.more.get());
        final RatisInstanceGroup group = new RatisInstanceGroup(settings, appliers, EXECUTOR).start();
        final InstanceLeaderElectorUseCase elector = new InstanceLeaderElectorUseCase(group);
        final MeterRegistry metrics = new SimpleMeterRegistry();
        new InstanceGroupMetrics(elector, metrics);
        final InstanceGroupHealthIndicator health = new InstanceGroupHealthIndicator(
                new StaticListableBeanFactory(Map.of("elector", elector)).getBeanProvider(
                        InstanceLeaderElectorUseCase.class));
        synchronized (this.running) {
            this.running.put(id, new Running(group, elector, applier, other, health, metrics));
        }
    }

    /**
     * @param id a running peer started {@link #with(Supplier)} {@link LeaderJobHeartbeats}
     * @return its leadership, as its leader-only jobs follow it
     */
    public InstanceGroupLeaderElection leaderElection(final String id) {
        return new InstanceGroupLeaderElection(running(id).group(), (LeaderJobHeartbeats) running(id).other(),
                REQUEST_TIMEOUT);
    }

    /**
     * @param id a running peer
     * @return its entries as the other modules propose them
     */
    public InstanceGroupSharedEntries sharedEntries(final String id) {
        return new InstanceGroupSharedEntries(running(id).group());
    }

    /** @param id the peer to stop */
    public void stop(final String id) {
        final Running peer;
        synchronized (this.running) {
            peer = this.running.remove(id);
        }
        if (peer != null) {
            try {
                peer.group().close();
            } catch (final IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }
    }

    /** @param id the stopped peer whose storage is lost */
    public void wipe(final String id) {
        try (Stream<Path> files = Files.walk(this.directory.resolve(id))) {
            files.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /**
     * @param timeout how long to wait
     * @return the leader every running peer knows, once they agree on one
     */
    public Optional<String> awaitLeader(final Duration timeout) {
        final long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            final List<GroupStatus> statuses = ids().stream().map(this::status).toList();
            final Optional<String> leader = statuses.getFirst().knownLeader();
            if (leader.isPresent() && ids().contains(leader.get())
                    && statuses.stream().allMatch(status -> status.knownLeader().equals(leader))
                    && status(leader.get()).leads()) {
                return leader;
            }
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(20));
        }
        return Optional.empty();
    }

    /**
     * @param condition what to wait for
     * @param timeout   how long
     * @return whether it came true in time
     */
    public static boolean await(final BooleanSupplier condition, final Duration timeout) {
        final long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) {
                return true;
            }
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(20));
        }
        return condition.getAsBoolean();
    }

    /** @return the running peers */
    public List<String> ids() {
        synchronized (this.running) {
            return List.copyOf(this.running.keySet());
        }
    }

    /**
     * @param id a running peer
     * @return what it knows of the group
     */
    public GroupStatus status(final String id) {
        return running(id).elector().status();
    }

    /**
     * @param id a running peer
     * @return its readiness
     */
    public Health health(final String id) {
        return running(id).health().health();
    }

    /**
     * @param id   a running peer
     * @param name a gauge of the instance group
     * @return its value
     */
    public double gauge(final String id, final String name) {
        return running(id).metrics().get(name).gauge().value();
    }

    /**
     * @param id  the running peer that proposes
     * @param key the entry's idempotency key
     * @param metadata its metadata
     * @return completes once a majority stored it
     */
    public CompletableFuture<CommittedEntry> propose(final String id, final String key, final byte[] metadata) {
        return running(id).elector().propose(new GroupEntry(KIND, key, metadata));
    }

    /**
     * @param id a running peer
     * @return the idempotency keys its applier applied, in order
     */
    public List<String> applied(final String id) {
        return running(id).applier().keys();
    }

    /**
     * @param id a running peer
     * @return the applier {@link #with(Supplier)} made for it
     */
    public EntryApplier applier(final String id) {
        return running(id).other();
    }

    /**
     * @param id       the running peer that proposes
     * @param kind     the entry's kind
     * @param key      its idempotency key
     * @param metadata its metadata
     * @return completes once a majority stored it
     */
    public CompletableFuture<CommittedEntry> propose(final String id, final String kind, final String key,
            final byte[] metadata) {
        return running(id).elector().propose(new GroupEntry(kind, key, metadata));
    }

    /** @param id the running peer that takes a snapshot now */
    public void snapshot(final String id) {
        running(id).group().snapshot();
    }

    /**
     * @param id a running peer
     * @return whether it started without storage and rejoined as a listener
     */
    public boolean rejoinedAsListener(final String id) {
        return running(id).group().rejoinedAsListener();
    }

    /**
     * Starts a process that presents a certificate of another authority, as a peer of the group, and proposes one
     * entry.
     *
     * @param foreign the other authority
     * @param installation the installation's authority, whose instances it trusts
     * @return whether the group acknowledged its entry
     */
    public boolean intrude(final TestCertificateAuthority foreign, final TestCertificateAuthority installation) {
        final List<InstanceGroupSettings.Peer> all = new ArrayList<>(this.peers);
        final InstanceGroupSettings.Peer intruder = new InstanceGroupSettings.Peer("intruder", "localhost", freePort());
        all.add(intruder);
        final InstanceGroupSettings settings = new InstanceGroupSettings(intruder.id(), all, intruder.host(),
                intruder.port(), this.directory.resolve(intruder.id()), ELECTION_TIMEOUT, REQUEST_TIMEOUT, 10_000,
                tls(foreign, installation));
        try (RatisInstanceGroup group = new RatisInstanceGroup(settings, List.of(new RecordingApplier()), EXECUTOR)
                .start()) {
            group.propose(new GroupEntry(KIND, "intruder-entry", new byte[] { 1 })).join();
            return true;
        } catch (final RuntimeException | IOException _) {
            return false;
        }
    }

    private InstanceGroupSettings.Peer peer(final String id) {
        return this.peers.stream().filter(peer -> peer.id().equals(id)).findFirst().orElseThrow();
    }

    private Running running(final String id) {
        synchronized (this.running) {
            return Optional.ofNullable(this.running.get(id))
                    .orElseThrow(() -> new IllegalStateException("peer " + id + " is not running"));
        }
    }

    @Override
    public void close() {
        ids().forEach(this::stop);
    }

    /** Stops every peer and gives Ratis's log back to the build's output. */
    public void release() {
        close();
        this.ratis.close();
    }

    private record Running(RatisInstanceGroup group, InstanceLeaderElectorUseCase elector, RecordingApplier applier,
            EntryApplier other, InstanceGroupHealthIndicator health, MeterRegistry metrics) {
    }

    /** Records the idempotency keys of the entries it applied; its snapshot is that list. */
    static final class RecordingApplier implements EntryApplier {
        private final List<String> keys = Collections.synchronizedList(new ArrayList<>());

        @Override
        public String kind() {
            return KIND;
        }

        @Override
        public void apply(final long index, final GroupEntry entry) {
            this.keys.add(entry.idempotencyKey());
        }

        @Override
        public byte[] snapshot() {
            return String.join("\n", this.keys).getBytes(StandardCharsets.UTF_8);
        }

        @Override
        public void restore(final byte[] snapshot) {
            this.keys.clear();
            final String text = new String(snapshot, StandardCharsets.UTF_8);
            if (!text.isEmpty()) {
                this.keys.addAll(List.of(text.split("\n")));
            }
        }

        List<String> keys() {
            synchronized (this.keys) {
                return List.copyOf(this.keys);
            }
        }
    }
}
