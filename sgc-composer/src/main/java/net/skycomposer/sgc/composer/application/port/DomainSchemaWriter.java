package net.skycomposer.sgc.composer.application.port;

import org.jmolecules.architecture.hexagonal.SecondaryPort;

import net.skycomposer.sgc.composer.domain.DomainSchema;

/** Writes the compiled domain schema where the build publishes it. */
@SecondaryPort
public interface DomainSchemaWriter {
    /** @param schema the domain schema to write */
    void write(DomainSchema schema);
}
