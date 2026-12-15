package net.skycomposer.sgc.gateway;

import java.util.List;
import java.util.Optional;

import net.skycomposer.sgc.database.spi.ProviderException;
import net.skycomposer.sgc.database.spi.ProviderSession;
import net.skycomposer.sgc.database.spi.StructureCatalog;

/**
 * Opens a session of a reference database's catalog login (ADR-206). It is shared support: the statement intake, which
 * knows the reference databases and their providers, implements it, and the write intake reads structures with it.
 */
public interface ReferenceCatalogs {

    /**
     * @param reference the reference
     * @return the reference's catalog and a session of its catalog login; empty when it has no catalog login or its
     *         provider reads no structures
     * @throws ProviderException when the database refuses the login
     */
    Optional<CatalogSession> open(String reference) throws ProviderException;

    /** @return the names of every reference with a catalog login */
    List<String> references();

    /**
     * A session of a catalog login, used by one read at a time.
     *
     * @param catalog the reader of the database's structures
     * @param session the session
     */
    record CatalogSession(StructureCatalog catalog, ProviderSession session) {
    }
}
