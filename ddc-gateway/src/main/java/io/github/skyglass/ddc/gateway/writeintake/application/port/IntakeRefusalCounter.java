package io.github.skyglass.ddc.gateway.writeintake.application.port;

import org.jmolecules.architecture.hexagonal.Port;

/** Counts the refusals of the intake checks per check, as {@code ddc.intake.refused{check}}. */
@Port
public interface IntakeRefusalCounter {

    /** @param check the check that refused a statement */
    void count(String check);
}
