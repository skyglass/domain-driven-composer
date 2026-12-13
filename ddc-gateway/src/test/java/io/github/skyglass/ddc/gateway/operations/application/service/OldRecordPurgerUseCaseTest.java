package io.github.skyglass.ddc.gateway.operations.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import io.github.skyglass.ddc.gateway.ExpiringRecords;
import org.junit.jupiter.api.Test;

class OldRecordPurgerUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-07T12:00:00Z");
    private final List<String> calls = new ArrayList<>();

    // [utest -> dsn~old-records-purged-after-their-retention~1]
    @Test
    void deletesOneBatchOfEveryKindThatEndedBeforeTheRetention() {
        final var purge = new OldRecordPurgerUseCase(List.of(records("completed", 3), records("marks", 0)),
                Duration.ofDays(7), 100, Clock.fixed(NOW, ZoneOffset.UTC), () -> calls.add("fenced"));
        assertThat(purge.purge()).containsExactly(java.util.Map.entry("completed", 3), java.util.Map.entry("marks", 0));
        assertThat(calls).containsExactly("fenced", "completed before 2026-11-30T12:00:00Z, at most 100",
                "marks before 2026-11-30T12:00:00Z, at most 100");
    }

    // [utest -> dsn~restart-only-when-the-previous-execution-cannot-act~1]
    @Test
    void deletesNothingWhenTheFenceRefusesAFormerLeader() {
        final var purge = new OldRecordPurgerUseCase(List.of(records("completed", 3)), Duration.ofDays(7), 100,
                Clock.fixed(NOW, ZoneOffset.UTC), () -> {
                    throw new IllegalStateException("E-GW-65: a later term already wrote");
                });
        assertThatThrownBy(() -> purge.purge()).hasMessageContaining("E-GW-65");
        assertThat(calls).isEmpty();
    }

    @Test
    void needsABatchOfAtLeastOne() {
        final List<ExpiringRecords> none = List.of();
        final Duration week = Duration.ofDays(7);
        final Clock clock = Clock.systemUTC();
        assertThatThrownBy(() -> new OldRecordPurgerUseCase(none, week, 0, clock, () -> { }))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("at least 1");
    }

    private ExpiringRecords records(final String name, final int deleted) {
        return new ExpiringRecords() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public int deleteEndedBefore(final Instant cutoff, final int limit) {
                calls.add(name + " before " + cutoff + ", at most " + limit);
                return deleted;
            }
        };
    }
}
