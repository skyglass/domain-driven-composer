package net.skycomposer.sgc.gateway.intake.internal.adapter.postgresql;

import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import net.skycomposer.sgc.gateway.intake.domain.SchemaConfiguration;

/**
 * Every schema's configuration as the configuration database held it at most one refresh interval ago, so that routing
 * a statement does not read the database each time; the database stays the source of truth (ADR-52), and a change
 * this instance makes is seen at once, another instance's within the interval.
 */
// [impl -> dsn~route-by-a-snapshot-of-the-schema-configurations~1]
final class SchemaConfigurationSnapshot {
    private final Supplier<Map<String, SchemaConfiguration>> read;
    private final long refreshNanos;
    private final LongSupplier nanoTime;
    private final AtomicReference<Read> last = new AtomicReference<>();

    private record Read(Map<String, SchemaConfiguration> bySchema, long at) {
    }

    /**
     * @param read            reads every schema's configuration, by schema
     * @param refreshInterval how long a read is used; zero reads every time
     * @param nanoTime        the clock of the interval
     */
    SchemaConfigurationSnapshot(final Supplier<Map<String, SchemaConfiguration>> read, final Duration refreshInterval,
            final LongSupplier nanoTime) {
        this.read = read;
        this.refreshNanos = refreshInterval.toNanos();
        this.nanoTime = nanoTime;
    }

    /**
     * @param schemas the schemas to look up
     * @return the configuration of each schema that has one, by schema
     */
    Map<String, SchemaConfiguration> find(final Set<String> schemas) {
        final Map<String, SchemaConfiguration> bySchema = current();
        return schemas.stream().filter(bySchema::containsKey)
                .collect(Collectors.toMap(schema -> schema, bySchema::get));
    }

    /** @return every schema's configuration, by schema */
    Map<String, SchemaConfiguration> all() {
        return current();
    }

    /** Reads again at the next lookup, after this instance changed a configuration. */
    void changed() {
        this.last.set(null);
    }

    private Map<String, SchemaConfiguration> current() {
        final long now = this.nanoTime.getAsLong();
        final Read held = this.last.get();
        if (held != null && now - held.at() < this.refreshNanos) {
            return held.bySchema();
        }
        final Read fresh = new Read(Map.copyOf(this.read.get()), now);
        this.last.set(fresh);
        return fresh.bySchema();
    }
}
