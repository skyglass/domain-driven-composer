package net.skycomposer.fixtures.hexagonal.sample.application.service;

import net.skycomposer.sgc.ddd.ApplicationService;
import net.skycomposer.fixtures.hexagonal.sample.internal.adapter.jdbc.JdbcAdapter;

/** A use case that calls an adapter instead of a port, which ADR-20 forbids. */
@ApplicationService
public class ApplicationUsingAdapterUseCase {
    /** @param adapter the adapter it must not know */
    public void run(final JdbcAdapter adapter) {
        adapter.write();
    }
}
