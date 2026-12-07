package io.github.skyglass.fixtures.hexagonal.sample.internal.adapter.jdbc;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;

/** A secondary adapter for JDBC. */
@SecondaryAdapter
public class JdbcAdapter {
    /** Writes nothing. */
    public void write() {
        // the fixture only needs the type
    }
}
