package io.github.skyglass.fixtures.hexagonal.sample.internal.adapter.jdbc;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.transaction.annotation.Transactional;

/** An adapter that opens a transaction, which belongs to the application service (ADR-20, ADR-43). */
@SecondaryAdapter
public class TransactionalAdapter {
    /** Writes in a transaction of its own. */
    @Transactional
    public void write() {
        // the fixture only needs the annotation
    }
}
