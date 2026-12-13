package io.github.skyglass.ddc.gateway;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * The instance group's leadership as leader-only jobs follow it (ADR-196): its notifications start and stop the jobs,
 * a job's last success is a committed heartbeat that every instance reads, and a leader whose job keeps failing locally
 * transfers the leadership to a healthy peer.
 */
public interface LeaderElection {
    /** @param observer told at once, and at every change, whether this instance leads */
    void observeLeadership(Consumer<Boolean> observer);

    /**
     * @param kind the job's stable name
     * @param time when its run succeeded, recorded as a committed heartbeat
     */
    void recordSuccess(String kind, Instant time);

    /**
     * @param kind the job's stable name
     * @return the latest committed success of the job, if it has one
     */
    Optional<Instant> lastSuccess(String kind);

    /** @return whether the leadership moved to a healthy peer; false when there is none */
    boolean transferLeadership();

    /** @return how long a run takes at most when its job sets no run timeout */
    Duration requestTimeout();

    /**
     * @return the election of an instance without an instance group: it leads alone, keeps its heartbeats in memory,
     *         and has no peer to transfer to
     */
    static LeaderElection alone() {
        final Map<String, Instant> successes = new ConcurrentHashMap<>();
        return new LeaderElection() {
            @Override
            public void observeLeadership(final Consumer<Boolean> observer) {
                observer.accept(true);
            }

            @Override
            public void recordSuccess(final String kind, final Instant time) {
                successes.put(kind, time);
            }

            @Override
            public Optional<Instant> lastSuccess(final String kind) {
                return Optional.ofNullable(successes.get(kind));
            }

            @Override
            public boolean transferLeadership() {
                return false;
            }

            @Override
            public Duration requestTimeout() {
                return Duration.ofSeconds(5);
            }
        };
    }
}
