package io.github.skyglass.ddc.gateway;

/** One recurring task that may run only while this instance leads the instance group (ADR-196). */
@FunctionalInterface
public interface LeaderJob {
    /**
     * Runs one leader-owned slot.
     *
     * @throws LeaderJobFailure a classified failure: a dependency's only alerts, a local one may move the leadership
     */
    void run() throws LeaderJobFailure;
}
