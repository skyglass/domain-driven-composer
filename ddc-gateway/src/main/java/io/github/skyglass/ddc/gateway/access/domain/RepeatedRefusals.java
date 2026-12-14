package io.github.skyglass.ddc.gateway.access.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

import org.jmolecules.ddd.annotation.Service;

/**
 * Counts each client's refused logins within a sliding window, and tells when a client reaches the threshold, once per
 * window, so that one alert names a client that keeps being refused.
 */
@Service
public final class RepeatedRefusals {
    /** How many clients are counted before the ones without a refusal in the window are forgotten. */
    static final int MAX_CLIENTS = 10_000;
    private final int threshold;
    private final Duration window;
    private final Map<String, Deque<Instant>> refusals = new HashMap<>();
    private final Map<String, Instant> alerted = new HashMap<>();

    /**
     * @param threshold how many refusals within the window raise the alert
     * @param window    how long a refusal counts
     */
    public RepeatedRefusals(final int threshold, final Duration window) {
        if (threshold < 1 || window.isNegative() || window.isZero()) {
            throw new IllegalArgumentException("threshold and window must be positive");
        }
        this.threshold = threshold;
        this.window = window;
    }

    /**
     * @param client the refused client
     * @param at     when it was refused
     * @return whether this refusal reaches the threshold, and no alert of this client was raised within the window
     */
    public synchronized boolean refused(final String client, final Instant at) {
        if (this.refusals.size() > MAX_CLIENTS) {
            forgetBefore(at.minus(this.window));
        }
        final Deque<Instant> times = this.refusals.computeIfAbsent(client, name -> new ArrayDeque<>());
        times.addLast(at);
        while (!times.isEmpty() && !times.peekFirst().isAfter(at.minus(this.window))) {
            times.removeFirst();
        }
        final Instant last = this.alerted.get(client);
        if (times.size() >= this.threshold && (last == null || !last.isAfter(at.minus(this.window)))) {
            this.alerted.put(client, at);
            return true;
        }
        return false;
    }

    /** @return how many clients it counts now */
    synchronized int counted() {
        return this.refusals.size();
    }

    private void forgetBefore(final Instant since) {
        this.refusals.values().removeIf(times -> times.isEmpty() || !times.peekLast().isAfter(since));
        this.alerted.values().removeIf(at -> !at.isAfter(since));
    }
}
