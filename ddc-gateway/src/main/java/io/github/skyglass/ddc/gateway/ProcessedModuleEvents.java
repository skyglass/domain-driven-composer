package io.github.skyglass.ddc.gateway;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * The processed marks of module listeners (ADR-117): a listener calls {@link #markProcessed} in the transaction of its
 * effect, and has its effect only when the mark is new. Two deliveries of one event at once both see no mark; the
 * primary key fails the second one's transaction, and its retry finds the mark.
 */
@Component
public class ProcessedModuleEvents {
    private final JdbcClient jdbc;
    private final Clock clock;

    @Autowired
    ProcessedModuleEvents(final JdbcClient jdbc) {
        this(jdbc, Clock.systemUTC());
    }

    ProcessedModuleEvents(final JdbcClient jdbc, final Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /**
     * @param listener the listener's stable name
     * @param event the event it received
     * @return {@code true} when this is the event's first processing by the listener, which then has its effect;
     *         {@code false} for a redelivery or a resend, which has none
     */
    // [impl -> dsn~module-events-in-the-publication-registry~1]
    public boolean markProcessed(final String listener, final ModuleEvent event) {
        final UUID eventId = event.eventId();
        final boolean processed = jdbc
                .sql("SELECT count(*) FROM ddc.module_event_processed WHERE listener_id = ? AND event_id = ?")
                .params(listener, eventId).query(Long.class).single() > 0;
        if (processed) {
            return false;
        }
        jdbc.sql("INSERT INTO ddc.module_event_processed (listener_id, event_id, processed_at) VALUES (?, ?, ?)")
                .params(listener, eventId, OffsetDateTime.ofInstant(Instant.now(clock), ZoneOffset.UTC)).update();
        return true;
    }
}
