package io.github.skyglass.ddc.gateway.writeintake.application.port;

import java.util.Set;

import org.jmolecules.architecture.hexagonal.Port;

import io.github.skyglass.ddc.gateway.writeintake.domain.StructureView;

/**
 * The cached structures of the reference databases, read with each reference's catalog login (ADR-206). The cache is
 * derived, never a source of truth (ADR-52): a name it does not know is looked up in the catalog before any refusal.
 */
@Port
public interface CatalogStructures {

    /**
     * @param reference the reference database
     * @return the structures of the reference: cached ones, and those it did not know read from the catalog
     */
    StructureView view(String reference);

    /**
     * @param view a view of this cache
     * @return a view of the same reference that reads every structure again that was read before the given view was
     *         taken, at most once
     */
    StructureView readAgain(StructureView view);

    /**
     * @param reference the reference database
     * @param name      a name a check refused after reading the catalog again
     * @return whether the catalog confirmed the refusal of that name within {@code ddc.gateway.intake.unknown-name-ttl},
     *         so that it is not read again
     */
    boolean recentlyRefused(String reference, String name);

    /**
     * Remembers a name a check refused after reading the catalog again.
     *
     * @param reference the reference database
     * @param name      the name
     */
    void refused(String reference, String name);

    /**
     * Forgets the cached structures of schemas a statement changes.
     *
     * @param reference the reference database
     * @param schemas   the schemas
     */
    void forget(String reference, Set<String> schemas);
}
