package io.github.skyglass.ddc.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/**
 * A value planted in credentials, tokens, and customer data, searched for in logs, exception messages, and metrics, the
 * run-time evidence of ADR-136. The console output, which SLF4J and Logback write to, comes from Spring Boot's
 * {@code OutputCaptureExtension} as an evidence item; records of {@code java.util.logging} are captured here.
 */
public final class Canary implements AutoCloseable {
    /** The planted value; it appears nowhere else. */
    public static final String VALUE = "CANARY-7d41c9";

    private final Logger root = Logger.getLogger("");
    private final List<String> records = new CopyOnWriteArrayList<>();
    private final Handler handler = new Handler() {
        private final SimpleFormatter formatter = new SimpleFormatter();

        @Override
        public void publish(final LogRecord logRecord) {
            records.add(formatter.format(logRecord));
        }

        @Override
        public void flush() {
            // nothing is buffered
        }

        @Override
        public void close() {
            // nothing to release
        }
    };

    private Canary() {
        root.addHandler(handler);
    }

    /** @return a watch over the records of {@code java.util.logging}, to be closed after the test */
    public static Canary watch() {
        return new Canary();
    }

    /**
     * Fails when the planted value appears in a captured log record or in the text of any evidence item.
     *
     * @param evidence captured console output, exceptions with their causes and stack traces, meter registries, or any
     *                 other object whose text could leak
     */
    public void assertAbsent(final Object... evidence) {
        assertThat(records).as("the canary is in a log record").noneMatch(text -> text.contains(VALUE));
        for (final Object item : evidence) {
            assertThat(textOf(item)).as("the canary is in %s", item.getClass().getSimpleName()).doesNotContain(VALUE);
        }
    }

    private static String textOf(final Object item) {
        if (item instanceof final Throwable throwable) {
            final StringWriter trace = new StringWriter();
            throwable.printStackTrace(new PrintWriter(trace));
            return trace.toString();
        }
        return String.valueOf(item);
    }

    @Override
    public void close() {
        root.removeHandler(handler);
    }
}
