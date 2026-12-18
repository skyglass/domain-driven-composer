package net.skycomposer.sgc.gateway.writeintake.domain;

import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.skycomposer.sgc.errors.ErrorMessage;

/** The answer to a client that asks for the outcome of its asynchronous transactions. */
public sealed interface OutcomeReport {
    /** PostgreSQL's {@code invalid_datetime_format}. */
    String INVALID_DATETIME_FORMAT = "22007";
    /** PostgreSQL's {@code active_sql_transaction}. */
    String ACTIVE_SQL_TRANSACTION = "25001";

    /**
     * The outcomes the client may see.
     *
     * @param outcomes the outcomes, in the order of their schemas and positions
     */
    record Listed(List<AsynchronousOutcome> outcomes) implements OutcomeReport {
        /** Copies the outcomes. */
        public Listed {
            outcomes = List.copyOf(outcomes);
        }
    }

    /**
     * Why the client may not ask now.
     *
     * @param sqlState the SQLSTATE
     * @param message  the message, with its error code and mitigation
     */
    record Refused(String sqlState, String message) implements OutcomeReport {
    }

    /** A wait as a whole number and a unit, such as {@code 500 ms}. */
    Pattern WAIT_INTERVAL = Pattern.compile("\\s*+(\\d{1,9})\\s*+([a-z]++)\\s*+");
    /** The units of a wait, as PostgreSQL writes them in an interval. */
    Map<String, ChronoUnit> WAIT_UNITS = Map.ofEntries(Map.entry("ms", ChronoUnit.MILLIS),
            Map.entry("msec", ChronoUnit.MILLIS), Map.entry("msecs", ChronoUnit.MILLIS),
            Map.entry("millisecond", ChronoUnit.MILLIS), Map.entry("milliseconds", ChronoUnit.MILLIS),
            Map.entry("s", ChronoUnit.SECONDS), Map.entry("sec", ChronoUnit.SECONDS),
            Map.entry("secs", ChronoUnit.SECONDS), Map.entry("second", ChronoUnit.SECONDS),
            Map.entry("seconds", ChronoUnit.SECONDS), Map.entry("min", ChronoUnit.MINUTES),
            Map.entry("mins", ChronoUnit.MINUTES), Map.entry("minute", ChronoUnit.MINUTES),
            Map.entry("minutes", ChronoUnit.MINUTES));

    /**
     * @param text a wait as the client wrote it, a PostgreSQL interval such as {@code 1 s} or {@code 500 ms}
     * @param most the longest wait the gateway allows
     * @return the wait, at most the longest; empty when the text is no such interval
     */
    // [impl -> dsn~buffered-asynchronous-writes~1]
    static Optional<Duration> wait(final String text, final Duration most) {
        final Matcher interval = WAIT_INTERVAL.matcher(text.toLowerCase(Locale.ROOT));
        if (!interval.matches() || !WAIT_UNITS.containsKey(interval.group(2))) {
            return Optional.empty();
        }
        final Duration wait = Duration.of(Long.parseLong(interval.group(1)), WAIT_UNITS.get(interval.group(2)));
        return Optional.of(wait.compareTo(most) > 0 ? most : wait);
    }

    /**
     * @param text the wait that is no interval
     * @return the refusal of the wait
     */
    static Refused invalidWait(final String text) {
        return new Refused(INVALID_DATETIME_FORMAT, ErrorMessage.error("E-SGC-133")
                .message("The wait {{wait}} of SHOW GATEWAY OUTCOME is no interval the gateway reads.", text)
                .mitigation("Write the wait as a whole number of milliseconds, seconds, or minutes, such as '500 ms' "
                        + "or '2 s'; the gateway waits at most sgc.gateway.buffer.read-your-writes-timeout.")
                .toString());
    }

    /** @return the refusal of the statement inside a transaction, where the session cannot be asked for its rights */
    static Refused insideATransaction() {
        return new Refused(ACTIVE_SQL_TRANSACTION, ErrorMessage.error("E-SGC-134")
                .message("SHOW GATEWAY OUTCOME cannot run inside a transaction: the gateway asks the session for its "
                        + "rights outside one.")
                .mitigation("End the transaction with COMMIT or ROLLBACK, and ask for the outcome outside a "
                        + "transaction.")
                .toString());
    }
}
