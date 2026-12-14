package io.github.skyglass.ddc.gateway.operations.internal.adapter.raft;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;

import io.github.skyglass.ddc.errors.ErrorMessage;
import io.github.skyglass.ddc.gateway.LeaderElection;

/**
 * The leadership of the instance group as leader-only jobs follow it (ADR-196): the state machine's leader
 * notifications start and stop them, a job's success is a committed heartbeat, and a transfer goes to another peer.
 */
@SecondaryAdapter
public final class InstanceGroupLeaderElection implements LeaderElection {
    private final RatisInstanceGroup group;
    private final LeaderJobHeartbeats heartbeats;
    private final Duration requestTimeout;

    /**
     * @param group          the instance group
     * @param heartbeats     the committed heartbeats, an applier of the group
     * @param requestTimeout how long a heartbeat waits for its commit, and a run without its own timeout takes at most
     */
    public InstanceGroupLeaderElection(final RatisInstanceGroup group, final LeaderJobHeartbeats heartbeats,
            final Duration requestTimeout) {
        this.group = Objects.requireNonNull(group, "group must not be null");
        this.heartbeats = Objects.requireNonNull(heartbeats, "heartbeats must not be null");
        this.requestTimeout = Objects.requireNonNull(requestTimeout, "requestTimeout must not be null");
    }

    @Override
    public void observeLeadership(final Consumer<Boolean> observer) {
        this.group.observeLeadership(observer);
    }

    // [impl -> dsn~raft-groups-coordinate-the-gateway~1]
    @Override
    public void recordSuccess(final String kind, final Instant time) {
        try {
            this.group.propose(LeaderJobHeartbeats.entry(kind, time)).get(this.requestTimeout.toMillis(),
                    TimeUnit.MILLISECONDS);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw notRecorded(kind, exception);
        } catch (final ExecutionException | TimeoutException exception) {
            throw notRecorded(kind, exception);
        }
    }

    private static IllegalStateException notRecorded(final String kind, final Exception cause) {
        return new IllegalStateException(ErrorMessage.error("E-DDC-73")
                .message("The heartbeat of the leader job {{job}} was not committed: {{cause}}.", kind,
                        cause.getMessage())
                .mitigation("Start enough instances that a majority of the instance group runs; the job's next success "
                        + "records it again.")
                .toString(), cause);
    }

    @Override
    public Optional<Instant> lastSuccess(final String kind) {
        return this.heartbeats.lastSuccess(kind);
    }

    @Override
    public boolean transferLeadership() {
        return this.group.transferLeadership();
    }

    @Override
    public Duration requestTimeout() {
        return this.requestTimeout;
    }
}
