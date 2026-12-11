package io.github.skyglass.ddc.gateway.intake.application.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.IntSupplier;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import io.github.skyglass.ddc.database.spi.GatewayAnswer;
import io.github.skyglass.ddc.database.spi.LoginKind;
import io.github.skyglass.ddc.database.spi.ProviderSession;
import io.github.skyglass.ddc.database.spi.SessionLease;
import io.github.skyglass.ddc.ddd.ApplicationService;
import io.github.skyglass.ddc.gateway.intake.application.port.ProtocolSessionCounter;
import io.github.skyglass.ddc.gateway.intake.domain.ProtocolSessions;
import io.github.skyglass.ddc.gateway.intake.domain.Refusal;

/**
 * Keeps one instance's protocol sessions ({@code uc~statement-intake.protocol-session-keeper~1}, ADR-181): it leases a
 * session while the rules of {@link ProtocolSessions} admit it, and drains them before the instance shuts down. The
 * limit is the instance's own (ADR-52): a session runs on its instance for its whole connection.
 */
@ApplicationService
@Service
public class ProtocolSessionKeeperUseCase {
    private static final String CLIENT_SECRET = "client-secret";
    /** Counts nothing, for a keeper outside the application. */
    private static final ProtocolSessionCounter NOTHING_COUNTED = new ProtocolSessionCounter() {
        @Override
        public void watchOpen(final String protocol, final IntSupplier openSessions) {
            // nothing to watch
        }

        @Override
        public void refused(final String protocol, final String reason) {
            // nothing to count
        }

        @Override
        public void login(final String protocol, final String kind, final boolean accepted) {
            // nothing to count
        }

        @Override
        public void idleCursor(final String outcome) {
            // nothing to count
        }
    };

    private final ProtocolSessions rules;
    private final InstantSource clock;
    private final ProtocolSessionCounter counter;
    private final boolean clientSecrets;
    private final Set<Lease> open = new HashSet<>();
    private final Set<String> watched = new HashSet<>();
    private Instant drainStart;
    private CompletableFuture<Void> drained = new CompletableFuture<>();

    @Autowired
    ProtocolSessionKeeperUseCase(@Value("${ddc.gateway.protocol.max-sessions:10000}") final int maxSessions,
            @Value("${ddc.gateway.protocol.drain-timeout:20s}") final Duration drainTimeout,
            @Value("${ddc.gateway.protocol.password-logins:postgresql}") final String passwordLogins,
            final ProtocolSessionCounter counter) {
        this(new ProtocolSessions(maxSessions, drainTimeout), Clock.systemUTC(), counter,
                CLIENT_SECRET.equals(passwordLogins));
    }

    /**
     * A keeper that counts nothing, such as a test's own instance beside the application.
     *
     * @param rules the session limit and the drain timeout
     * @param clock the time now
     */
    public ProtocolSessionKeeperUseCase(final ProtocolSessions rules, final InstantSource clock) {
        this(rules, clock, NOTHING_COUNTED, false);
    }

    /**
     * @param rules         the session limit and the drain timeout
     * @param clock         the time now
     * @param counter       counts the sessions and logins
     * @param clientSecrets whether a token login is a client's secret that the gateway exchanged
     */
    public ProtocolSessionKeeperUseCase(final ProtocolSessions rules, final InstantSource clock,
            final ProtocolSessionCounter counter, final boolean clientSecrets) {
        this.rules = rules;
        this.clock = clock;
        this.counter = counter;
        this.clientSecrets = clientSecrets;
    }

    /** @return the session limit and the drain timeout */
    public ProtocolSessions rules() {
        return this.rules;
    }

    /**
     * @param protocol the protocol the session speaks, such as {@code postgresql} or {@code websocket}, which its
     *                 meters carry
     * @return a lease of one more session, or a refused one when the instance is full or drains; the limit counts
     *         the sessions of every protocol together
     */
    public synchronized SessionLease lease(final String protocol) {
        if (this.watched.add(protocol)) {
            this.counter.watchOpen(protocol, () -> openSessions(protocol));
        }
        final Optional<Refusal> refusal = this.rules.refusal(this.open.size(), this.drainStart != null);
        if (refusal.isPresent()) {
            this.counter.refused(protocol, ProtocolSessions.TOO_MANY_CONNECTIONS.equals(refusal.get().sqlState())
                    ? "limit" : "drain");
            return new RefusedLease(answer(refusal.get()));
        }
        final Lease lease = new Lease(protocol, this.clock.instant(), this::changed, this::closed);
        this.open.add(lease);
        return lease;
    }

    /**
     * Counts how a login of the database's own protocol ended.
     *
     * @param protocol the protocol the session speaks
     * @param kind     how the client logged in
     * @param accepted whether the login was accepted
     */
    public void loginEnded(final String protocol, final LoginKind kind, final boolean accepted) {
        loginEnded(protocol, switch (kind) {
            case PASSWORD -> "password";
            case TOKEN -> this.clientSecrets ? CLIENT_SECRET : "token";
        }, accepted);
    }

    /**
     * Counts how a login ended.
     *
     * @param protocol the protocol the session speaks
     * @param kind     how the client logged in: {@code password}, {@code token}, or {@code client-secret}
     * @param accepted whether the login was accepted
     */
    public void loginEnded(final String protocol, final String kind, final boolean accepted) {
        this.counter.login(protocol, kind, accepted);
    }

    /**
     * Counts an open result that the gateway released or closed after its client stopped reading it (ADR-187).
     *
     * @param release what the release did; nothing is counted when no result held anything
     */
    public void idleResultReleased(final ProviderSession.IdleRelease release) {
        if (release == ProviderSession.IdleRelease.RELEASED || release == ProviderSession.IdleRelease.CLOSED) {
            this.counter.idleCursor(release.name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    /** @return the sessions open now, of every protocol */
    public synchronized int openSessions() {
        return this.open.size();
    }

    /**
     * @param protocol a protocol
     * @return the sessions of that protocol open now
     */
    public synchronized int openSessions(final String protocol) {
        return (int) this.open.stream().filter(lease -> lease.protocol.equals(protocol)).count();
    }

    /** Starts the drain: no new session, and every idle session ends at once. A second call changes nothing. */
    public void drain() {
        final List<Lease> ending;
        synchronized (this) {
            if (this.drainStart == null) {
                this.drainStart = this.clock.instant();
                if (this.open.isEmpty()) {
                    this.drained.complete(null);
                }
            }
            ending = due();
        }
        end(ending);
    }

    /** Ends every session whose end has come, such as each one still in a transaction at the drain deadline. */
    public void endDue() {
        final List<Lease> ending;
        synchronized (this) {
            ending = due();
        }
        end(ending);
    }

    /** @return when the sessions still in a transaction end; empty while the instance does not drain */
    public synchronized Optional<Instant> drainDeadline() {
        return Optional.ofNullable(this.drainStart).map(this.rules::drainDeadline);
    }

    /** @return completes when the drain started and the last session ended */
    public synchronized CompletableFuture<Void> drained() {
        return this.drained;
    }

    /** Takes sessions again after a drain, when the instance starts again. */
    public synchronized void resume() {
        if (this.drainStart != null) {
            this.drainStart = null;
            this.drained = new CompletableFuture<>();
        }
    }

    private void changed(final Lease lease, final boolean inTransaction) {
        final boolean ending;
        synchronized (this) {
            lease.idleSince = inTransaction ? null : this.clock.instant();
            ending = !inTransaction && this.drainStart != null;
        }
        if (ending) {
            endDue();
        }
    }

    private synchronized void closed(final Lease lease) {
        if (this.open.remove(lease) && this.open.isEmpty() && this.drainStart != null) {
            this.drained.complete(null);
        }
    }

    private List<Lease> due() {
        if (this.drainStart == null) {
            return List.of();
        }
        final Instant now = this.clock.instant();
        final List<Lease> ending = new ArrayList<>();
        for (final Lease lease : this.open) {
            final Instant end = lease.idleSince == null ? this.rules.drainDeadline(this.drainStart)
                    : this.rules.endOfIdle(this.drainStart, lease.idleSince);
            if (!end.isAfter(now)) {
                ending.add(lease);
            }
        }
        return ending;
    }

    /** Completes the ends outside the lock: a plugin may write to its client when a session ends. */
    private void end(final List<Lease> ending) {
        if (ending.isEmpty()) {
            return;
        }
        final GatewayAnswer.Refused end = answer(this.rules.drainEnd());
        ending.forEach(lease -> lease.end.complete(end));
    }

    private static GatewayAnswer.Refused answer(final Refusal refusal) {
        return new GatewayAnswer.Refused(refusal.sqlState(), refusal.message());
    }

    /**
     * One open session: idle since a time, or in a transaction when {@code idleSince} is {@code null}, which the keeper
     * guards. It tells the keeper through its callbacks, so that no use case is called from outside (ADR-19).
     */
    private static final class Lease implements SessionLease {
        private final CompletableFuture<GatewayAnswer.Refused> end = new CompletableFuture<>();
        private final String protocol;
        private final BiConsumer<Lease, Boolean> changed;
        private final Consumer<Lease> closed;
        private Instant idleSince;

        Lease(final String protocol, final Instant admitted, final BiConsumer<Lease, Boolean> changed,
                final Consumer<Lease> closed) {
            this.protocol = protocol;
            this.idleSince = admitted;
            this.changed = changed;
            this.closed = closed;
        }

        @Override
        public Optional<GatewayAnswer.Refused> refusal() {
            return Optional.empty();
        }

        @Override
        public CompletableFuture<GatewayAnswer.Refused> end() {
            return this.end;
        }

        @Override
        public void inTransaction(final boolean inTransaction) {
            this.changed.accept(this, inTransaction);
        }

        @Override
        public void close() {
            this.closed.accept(this);
        }
    }

    /** A session the instance does not take. */
    private record RefusedLease(GatewayAnswer.Refused refused) implements SessionLease {
        @Override
        public Optional<GatewayAnswer.Refused> refusal() {
            return Optional.of(this.refused);
        }

        @Override
        public CompletableFuture<GatewayAnswer.Refused> end() {
            return CompletableFuture.completedFuture(this.refused);
        }

        @Override
        public void inTransaction(final boolean inTransaction) {
            // never leased
        }

        @Override
        public void close() {
            // never leased
        }
    }
}
