package net.skycomposer.sgc.gateway.access.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

class FreshGrantReadsTest {
    private static final Instant START = Instant.parse("2026-12-18T12:00:00Z");

    @Test
    void forgetsSchemasReadBeforeTheIntervalWhenManyAreCounted() {
        final FreshGrantReads reads = new FreshGrantReads(Duration.ofSeconds(1));
        for (int schema = 0; schema <= FreshGrantReads.MAX_SCHEMAS; ++schema) {
            assertThat(reads.mayRead("rewind-bank", "s" + schema, START)).isTrue();
        }
        assertThat(reads.mayRead("rewind-bank", "late", START.plusMillis(500))).isTrue();
        assertThat(reads.counted()).isEqualTo(FreshGrantReads.MAX_SCHEMAS + 2);
        assertThat(reads.mayRead("rewind-bank", "later", START.plusSeconds(2))).isTrue();
        assertThat(reads.counted()).isEqualTo(1);
    }

    @Test
    void refusesAnIntervalThatIsNotPositive() {
        assertThatIllegalArgumentException().isThrownBy(() -> new FreshGrantReads(Duration.ZERO));
        assertThatIllegalArgumentException().isThrownBy(() -> new FreshGrantReads(Duration.ofSeconds(-1)));
    }
}
