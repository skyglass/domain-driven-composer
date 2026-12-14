package io.github.skyglass.ddc.gateway.writeintake.domain;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * A write the database would certainly refuse, refused at intake in the database's words (ADR-208).
 *
 * @param check    the check that refused it, as the metric names it: {@code unknown-table}, {@code unknown-column},
 *                 {@code unknown-function}, or {@code ambiguous-column}
 * @param name     the name the check refused, which the catalog is asked about once more before the refusal stands
 * @param sqlState the SQLSTATE the database answers it with
 * @param message  the message, with its error code and mitigation
 */
@ValueObject
public record IntakeRefusal(String check, String name, String sqlState, String message) {
}
