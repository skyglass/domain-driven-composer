package io.github.skyglass.fixtures.hexagonal.sample.internal.adapter.jdbc;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.transaction.annotation.Transactional;

/** An adapter whose every method opens a transaction, which belongs to the application service (ADR-20, ADR-43). */
@SecondaryAdapter
@Transactional
public class TransactionalAdapterClass {
}
