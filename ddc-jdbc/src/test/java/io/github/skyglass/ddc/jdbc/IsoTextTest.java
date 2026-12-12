package io.github.skyglass.ddc.jdbc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class IsoTextTest {
    @ParameterizedTest
    @ValueSource(strings = { "2026-12-10T12:00Z", "2026-12-10T12:00:05Z", "2026-12-10T12:00:05.1+01:00",
            "2026-12-10T12:00:05.123456-05:30", "2026-12-10T23:59:59.999999999+14:00", "2026-12-10T12:00:05+05:30:15",
            "2026-12-10T12:00+01:00", "0001-01-01T00:00:00.000001Z", "+12026-12-10T12:00Z", "2026-12-10T12:00:05+01",
            "2026-12-10T12:00:05.1234567890+01:00", "2026-12-10T12:00:5+01:00", "2026-12-10", "2026-12-10T12:00",
            "2026-12-10T12:00:05+25:00", "2026-12-10T12:00:05+1:00" })
    void readsADateTimeWithAnOffsetAsTheJdkDoes(final String text) {
        assertSame(() -> OffsetDateTime.parse(text), () -> IsoText.offsetDateTime(text));
    }

    @ParameterizedTest
    @ValueSource(strings = { "2026-12-10T12:00", "2026-12-10T12:00:05", "2026-12-10T12:00:05.5",
            "2026-12-10T12:00:05.123456789", "2026-02-29T12:00", "2026-13-10T12:00", "2026-12-1aT12:00",
            "2026-12-10 12:00", "2026-12-10T12:00:05.", "2026-12-10T12:00:05x1", "2026-12-10T12:0", "2O26-12-10T12:00",
            "2026-1x-10T12:00", "2026-12-x0T12:00", "2026-12-10Tx2:00", "2026-12-10T12:x0", "2026-12-10T12:00:x5",
            "2026-12-10T12:00:05.12x", "2026/12-10T12:00", "2026-12/10T12:00", "2026-12-10T12-00", "2026-12-10T12:00-05" })
    void readsADateTimeWithoutAnOffsetAsTheJdkDoes(final String text) {
        assertSame(() -> LocalDateTime.parse(text), () -> IsoText.localDateTime(text));
    }

    private static void assertSame(final java.util.function.Supplier<Object> jdk,
            final java.util.function.Supplier<Object> fast) {
        final Object expected;
        try {
            expected = jdk.get();
        } catch (final DateTimeParseException refused) {
            assertThatThrownBy(fast::get).isInstanceOf(DateTimeParseException.class);
            return;
        }
        assertThat(fast.get()).isEqualTo(expected);
    }
}
