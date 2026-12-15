package net.skycomposer.sgc.gateway.intake.application.port;

import java.util.List;
import java.util.Optional;

import org.jmolecules.architecture.hexagonal.Port;

import net.skycomposer.sgc.gateway.intake.domain.ReferenceDatabase;

/** The reference databases the gateway is configured with. */
@Port
public interface ReferenceDatabases {
    /**
     * @param name a reference's name
     * @return the reference of that name, if one is configured
     */
    Optional<ReferenceDatabase> find(String name);

    /** @return every configured reference */
    List<ReferenceDatabase> all();
}
