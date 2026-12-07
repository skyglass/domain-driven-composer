package io.github.skyglass.fixtures.hexagonal.sample.application;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;

/** An adapter outside internal.adapter, which ADR-20 forbids. */
@SecondaryAdapter
public class AdapterInTheApplication {
}
