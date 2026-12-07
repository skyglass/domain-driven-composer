package io.github.skyglass.fixtures.hexagonal.sample.internal.adapter.web;

import io.github.skyglass.fixtures.hexagonal.sample.internal.adapter.jdbc.JdbcAdapter;
import org.jmolecules.architecture.hexagonal.PrimaryAdapter;

/** A web adapter that calls the JDBC adapter instead of a use case, which ADR-20 forbids. */
@PrimaryAdapter
public class WebAdapterCallingJdbc {
    /** @param adapter the other technology's adapter */
    public void handle(final JdbcAdapter adapter) {
        adapter.write();
    }
}
