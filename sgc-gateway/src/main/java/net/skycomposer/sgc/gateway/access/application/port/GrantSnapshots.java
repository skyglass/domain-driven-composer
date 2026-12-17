package net.skycomposer.sgc.gateway.access.application.port;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import org.jmolecules.architecture.hexagonal.Port;

import net.skycomposer.sgc.database.spi.SchemaGrants;
import net.skycomposer.sgc.gateway.access.domain.GrantSnapshot;

/**
 * The grant snapshots every instance decides from, as the instance group commits them (ADR-146): one entry per schema
 * when its grants changed, and one per reference with the time of each refresh.
 */
@Port
public interface GrantSnapshots {
    /**
     * @param reference the schema's reference
     * @param schema    the schema
     * @return the schema's snapshot as this instance applied it; empty when it has none
     */
    Optional<GrantSnapshot> snapshot(String reference, String schema);

    /**
     * Records a schema's grants, which every instance applies; a failed proposal is logged, and the next refresh
     * proposes them again.
     *
     * @param reference the schema's reference
     * @param grants    the grants
     * @param read      when they were read
     */
    void recordGrants(String reference, SchemaGrants grants, Instant read);

    /**
     * Records a refresh of a reference that read the grants of its schemas.
     *
     * @param reference the reference
     * @param schemas   the schemas it read
     * @param refreshed when it read them
     */
    void refreshed(String reference, Set<String> schemas, Instant refreshed);
}
