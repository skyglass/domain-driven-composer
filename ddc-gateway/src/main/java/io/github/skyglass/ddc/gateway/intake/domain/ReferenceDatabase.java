package io.github.skyglass.ddc.gateway.intake.domain;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * A reference database the gateway passes statements through to.
 *
 * @param name     its name, as schema configurations and a login's {@code database} name it
 * @param host     its host, which its certificate must name
 * @param port     its port
 * @param database the database a session logs into
 * @param provider the database provider that reaches it, the scheme of its address, such as {@code postgresql}
 */
@ValueObject
public record ReferenceDatabase(String name, String host, int port, String database, String provider) {
}
