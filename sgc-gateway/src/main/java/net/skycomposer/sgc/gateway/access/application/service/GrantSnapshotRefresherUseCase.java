package net.skycomposer.sgc.gateway.access.application.service;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import net.skycomposer.sgc.database.spi.ProviderException;
import net.skycomposer.sgc.database.spi.SchemaGrants;
import net.skycomposer.sgc.database.spi.SessionRole;
import net.skycomposer.sgc.database.spi.StatementAnalysis;
import net.skycomposer.sgc.ddd.ApplicationService;
import net.skycomposer.sgc.errors.ErrorMessage;
import net.skycomposer.sgc.gateway.access.application.port.GrantCatalog;
import net.skycomposer.sgc.gateway.access.application.port.GrantSnapshots;
import net.skycomposer.sgc.gateway.access.domain.GrantRefusal;
import net.skycomposer.sgc.gateway.access.domain.GrantSnapshot;
import net.skycomposer.sgc.gateway.access.domain.GrantedWrite;

/**
 * Keeps the grant snapshots of the buffered schemas, which decide their asynchronous writes
 * ({@code uc~access.grant-snapshot-refresher~1}, ADR-146): the leader reads the grants of every buffered schema from its
 * reference's catalog and records the schemas whose grants changed, and the time of the refresh; every instance decides
 * from what it applied, and reads at once a schema without a snapshot, or one whose snapshot is older than its maximum
 * age or does not know the write's table or columns yet.
 */
@ApplicationService
public class GrantSnapshotRefresherUseCase {
    private static final Logger LOG = System.getLogger(GrantSnapshotRefresherUseCase.class.getName());

    private final GrantCatalog catalog;
    private final GrantSnapshots snapshots;
    private final Supplier<Instant> clock;
    private final Duration maxAge;

    /**
     * @param catalog   the references' catalogs
     * @param snapshots the snapshots of the instance group
     * @param clock     the time now
     * @param maxAge    how old a snapshot may be before it decides nothing ({@code snapshot-max-age})
     */
    public GrantSnapshotRefresherUseCase(final GrantCatalog catalog, final GrantSnapshots snapshots,
            final Supplier<Instant> clock, final Duration maxAge) {
        this.catalog = catalog;
        this.snapshots = snapshots;
        this.clock = clock;
        this.maxAge = maxAge;
    }

    /**
     * Reads the grants of every buffered schema, records the ones that changed, and the time of the refresh of each
     * reference whose catalog it read; a reference whose catalog it cannot read keeps its snapshots.
     *
     * @return the references whose catalog it could not read
     */
    // [impl -> dsn~grant-snapshot-as-events~1]
    public List<String> refresh() {
        final List<String> failed = new ArrayList<>();
        for (final Map.Entry<String, Set<String>> buffered : this.catalog.bufferedSchemas().entrySet()) {
            final String reference = buffered.getKey();
            final Instant now = this.clock.get();
            final Map<String, SchemaGrants> read;
            try {
                read = this.catalog.read(reference, buffered.getValue());
            } catch (final ProviderException | RuntimeException exception) {
                LOG.log(Level.WARNING, () -> ErrorMessage.warning("W-SGC-128")
                        .message("The grant snapshot of reference {{reference}} keeps its grants, because the catalog "
                                + "cannot be read: {{cause}}.", reference, String.valueOf(exception.getMessage()))
                        .mitigation("Check the catalog login of the reference; asynchronous writes are refused with "
                                + "E-SGC-125 once the snapshot is older than sgc.gateway.authorization.snapshot-max-age.")
                        .toString());
                failed.add(reference);
                continue;
            }
            read.forEach((schema, grants) -> {
                final boolean changed = this.snapshots.snapshot(reference, schema)
                        .map(snapshot -> !snapshot.grants().equals(grants)).orElse(true);
                if (changed) {
                    this.snapshots.recordGrants(reference, grants, now);
                }
            });
            this.snapshots.refreshed(reference, read.keySet(), now);
        }
        return List.copyOf(failed);
    }

    /**
     * @param reference the reference the write goes to
     * @param schema    the schema of its table
     * @param role      the role the session runs as
     * @param sql       the write as the client sent it
     * @param analysis  what the grammar found in it
     * @return why the write is refused; empty when the snapshot allows it
     */
    // [impl -> dsn~grant-snapshot-as-events~1]
    public Optional<GrantRefusal> refusal(final String reference, final String schema, final SessionRole role,
            final String sql, final StatementAnalysis analysis) {
        final Optional<GrantedWrite> write = GrantedWrite.from(sql, schema, analysis);
        if (write.isEmpty()) {
            return Optional.empty();
        }
        final Instant now = this.clock.get();
        final Optional<GrantSnapshot> recorded = this.snapshots.snapshot(reference, write.get().schema());
        final Optional<GrantSnapshot> snapshot = recorded.filter(found -> found.covers(write.get(), now, this.maxAge))
                .or(() -> readAtOnce(reference, write.get().schema(), now)).or(() -> recorded);
        return snapshot.map(found -> found.refusal(role, write.get(), now, this.maxAge))
                .orElseGet(() -> Optional.of(GrantSnapshot.notKnown(write.get())));
    }

    private Optional<GrantSnapshot> readAtOnce(final String reference, final String schema, final Instant now) {
        try {
            final Optional<SchemaGrants> grants = this.catalog.read(reference, schema);
            grants.ifPresent(read -> this.snapshots.recordGrants(reference, read, now));
            return grants.map(read -> new GrantSnapshot(read, now));
        } catch (final ProviderException | RuntimeException exception) {
            LOG.log(Level.WARNING, () -> ErrorMessage.warning("W-SGC-129")
                    .message("The grants of schema {{schema}} on reference {{reference}} cannot be read: {{cause}}.",
                            schema, reference, String.valueOf(exception.getMessage()))
                    .mitigation("Check the catalog login of the reference; the write is refused with E-SGC-125.")
                    .toString());
            return Optional.empty();
        }
    }
}
