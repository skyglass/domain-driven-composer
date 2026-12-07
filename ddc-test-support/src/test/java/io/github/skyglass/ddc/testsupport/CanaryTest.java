package io.github.skyglass.ddc.testsupport;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.logging.Logger;

import org.junit.jupiter.api.Test;

class CanaryTest {
    private static final Logger LOG = Logger.getLogger(CanaryTest.class.getName());

    // [utest -> dsn~no-sensitive-data-in-logs~1]
    @Test
    void passesWhenTheValueAppearsNowhere() {
        try (Canary canary = Canary.watch()) {
            LOG.info("login of anna refused");
            assertThatCode(() -> canary.assertAbsent("console", new IllegalStateException("refused")))
                    .doesNotThrowAnyException();
        }
    }

    // [utest -> dsn~no-sensitive-data-in-logs~1]
    @Test
    void findsTheValueInALogRecord() {
        try (Canary canary = Canary.watch()) {
            LOG.info("password " + Canary.VALUE);
            assertThatThrownBy(canary::assertAbsent).hasMessageContaining("log record");
        }
    }

    // [utest -> dsn~no-sensitive-data-in-logs~1]
    @Test
    void findsTheValueInTheCauseOfAnException() {
        try (Canary canary = Canary.watch()) {
            final Exception leak = new IllegalStateException("refused", new RuntimeException(Canary.VALUE));
            assertThatThrownBy(() -> canary.assertAbsent(leak)).hasMessageContaining("IllegalStateException");
        }
    }

    // [utest -> dsn~no-sensitive-data-in-logs~1]
    @Test
    void findsTheValueInCapturedOutput() {
        try (Canary canary = Canary.watch()) {
            final StringBuilder output = new StringBuilder("token=").append(Canary.VALUE);
            assertThatThrownBy(() -> canary.assertAbsent(output)).hasMessageContaining("StringBuilder");
        }
    }
}
