package io.github.skyglass.ddc.gateway;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * The records of module events that the record purge deletes after their retention (ADR-159): completed publications,
 * failed publications (the dead letters of ADR-134, each named in the log), and processed marks. The retention is the
 * idempotency window: an event resent after its processed mark is gone has its effect again. Spring Modulith's
 * completion mode stays {@code update}, so only this purge deletes.
 */
@Configuration(proxyBeanMethods = false)
public class ModuleEventRecordsConfiguration {
    private static final Logger LOG = System.getLogger(ModuleEventRecordsConfiguration.class.getName());

    /**
     * @param jdbc the configuration database
     * @return the completed publications of the registry
     */
    // [impl -> dsn~old-records-purged-after-their-retention~1]
    @Bean
    public ExpiringRecords completedModuleEventPublications(final JdbcClient jdbc) {
        return expiring("completed module event publications", (cutoff, limit) -> jdbc.sql("""
                DELETE FROM ddc.event_publication WHERE id IN (SELECT id FROM ddc.event_publication
                WHERE completion_date IS NOT NULL AND completion_date < ? ORDER BY completion_date LIMIT ?)""")
                .params(Timestamp.from(cutoff), limit).update());
    }

    /**
     * @param jdbc the configuration database
     * @return the failed publications of the registry, each named in the log before it is deleted
     */
    // [impl -> dsn~old-records-purged-after-their-retention~1]
    @Bean
    public ExpiringRecords failedModuleEventPublications(final JdbcClient jdbc) {
        return expiring("failed module event publications", (cutoff, limit) -> {
            final List<UUID> failed = jdbc.sql("""
                    SELECT id FROM ddc.event_publication WHERE completion_date IS NULL AND status = 'FAILED'
                    AND COALESCE(last_resubmission_date, publication_date) < ?
                    ORDER BY publication_date LIMIT ?""").params(Timestamp.from(cutoff), limit).query(UUID.class)
                    .list();
            for (final UUID id : failed) {
                final String listener = jdbc.sql("SELECT listener_id FROM ddc.event_publication WHERE id = ?")
                        .param(id).query(String.class).single();
                LOG.log(Level.WARNING, () -> ErrorMessage.warning("W-DDC-6")
                        .message("The failed publication {{publication}} of listener {{listener}} passed its retention "
                                + "unresolved and is deleted.", id, listener)
                        .mitigation("Resubmit failed publications within ddc.gateway.purge.retention.").toString());
                jdbc.sql("DELETE FROM ddc.event_publication WHERE id = ?").param(id).update();
            }
            return failed.size();
        });
    }

    /**
     * @param jdbc the configuration database
     * @return the processed marks of module listeners
     */
    // [impl -> dsn~old-records-purged-after-their-retention~1]
    @Bean
    public ExpiringRecords moduleEventProcessedMarks(final JdbcClient jdbc) {
        return expiring("module event processed marks", (cutoff, limit) -> jdbc.sql("""
                DELETE FROM ddc.module_event_processed WHERE (listener_id, event_id) IN
                (SELECT listener_id, event_id FROM ddc.module_event_processed WHERE processed_at < ?
                ORDER BY processed_at LIMIT ?)""").params(Timestamp.from(cutoff), limit).update());
    }

    /** Deletes up to a limit of records that ended before a cutoff. */
    @FunctionalInterface
    interface Deletion {
        int delete(Instant cutoff, int limit);
    }

    static ExpiringRecords expiring(final String name, final Deletion deletion) {
        return new ExpiringRecords() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public int deleteEndedBefore(final Instant cutoff, final int limit) {
                return deletion.delete(cutoff, limit);
            }
        };
    }
}
