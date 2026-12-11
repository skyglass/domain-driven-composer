package io.github.skyglass.ddc.gateway.intake.internal.adapter.postgresql;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.gateway.intake.domain.SchemaConfiguration;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaMode;

// [utest -> dsn~route-by-a-snapshot-of-the-schema-configurations~1]
class SchemaConfigurationSnapshotTest {
    private static final SchemaConfiguration ACCOUNTS = new SchemaConfiguration("accounts", SchemaMode.PASS_THROUGH,
            "reference");

    private final Map<String, SchemaConfiguration> database = new HashMap<>(Map.of("accounts", ACCOUNTS));
    private final AtomicInteger reads = new AtomicInteger();
    private final AtomicLong now = new AtomicLong();

    private SchemaConfigurationSnapshot snapshot(final Duration interval) {
        return new SchemaConfigurationSnapshot(() -> {
            this.reads.incrementAndGet();
            return this.database;
        }, interval, this.now::get);
    }

    @Test
    void readsTheDatabaseOncePerInterval() {
        final SchemaConfigurationSnapshot snapshot = snapshot(Duration.ofSeconds(5));
        assertThat(snapshot.find(Set.of("accounts", "ledger"))).containsOnlyKeys("accounts");
        this.database.remove("accounts");
        this.now.addAndGet(Duration.ofSeconds(4).toNanos());
        assertThat(snapshot.find(Set.of("accounts"))).containsOnlyKeys("accounts");
        assertThat(this.reads).hasValue(1);
        this.now.addAndGet(Duration.ofSeconds(1).toNanos());
        assertThat(snapshot.find(Set.of("accounts"))).isEmpty();
        assertThat(this.reads).hasValue(2);
    }

    @Test
    void seesItsOwnInstancesChangeAtOnce() {
        final SchemaConfigurationSnapshot snapshot = snapshot(Duration.ofSeconds(5));
        snapshot.find(Set.of("accounts"));
        this.database.remove("accounts");
        snapshot.changed();
        assertThat(snapshot.find(Set.of("accounts"))).isEmpty();
    }

    @Test
    void readsForEveryStatementWithAZeroInterval() {
        final SchemaConfigurationSnapshot snapshot = snapshot(Duration.ZERO);
        snapshot.find(Set.of("accounts"));
        snapshot.find(Set.of("accounts"));
        assertThat(this.reads).hasValue(2);
    }
}
