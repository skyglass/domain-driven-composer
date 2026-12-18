package net.skycomposer.sgc.gateway.access.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import org.jmolecules.ddd.annotation.Service;

/**
 * Bounds the catalog reads that decide a refused asynchronous write again: each schema of a reference is read at most
 * once per minimum interval on this instance, so a client that keeps sending writes its role may not make cannot load
 * the catalog ({@code dom~fresh-grant-reads~1}, ADR-146).
 */
@Service
public final class FreshGrantReads {
    /** How many schemas are counted before the ones whose last read is older than the interval are forgotten. */
    static final int MAX_SCHEMAS = 10_000;
    private final Duration minInterval;
    private final Map<String, Instant> started = new HashMap<>();

    /** @param minInterval how long after a read the same schema is not read again ({@code snapshot-min-interval}) */
    public FreshGrantReads(final Duration minInterval) {
        if (minInterval.isNegative() || minInterval.isZero()) {
            throw new IllegalArgumentException("minInterval must be positive");
        }
        this.minInterval = minInterval;
    }

    /**
     * @param reference the schema's reference
     * @param schema    the schema
     * @param at        when the read would start
     * @return whether a read of the schema may start now, which then counts as started; false within the minimum
     *         interval after the last read of the schema
     */
    // [impl -> dsn~grant-snapshot-as-events~1]
    public synchronized boolean mayRead(final String reference, final String schema, final Instant at) {
        if (this.started.size() > MAX_SCHEMAS) {
            this.started.values().removeIf(last -> !at.isBefore(last.plus(this.minInterval)));
        }
        final String key = reference + "/" + schema;
        final Instant last = this.started.get(key);
        if (last != null && at.isBefore(last.plus(this.minInterval))) {
            return false;
        }
        this.started.put(key, at);
        return true;
    }

    /** @return how many schemas it counts now */
    synchronized int counted() {
        return this.started.size();
    }
}
