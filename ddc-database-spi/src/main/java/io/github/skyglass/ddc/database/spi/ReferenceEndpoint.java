package io.github.skyglass.ddc.database.spi;

/**
 * Where a reference database is reached.
 *
 * @param name     the reference's name, as schema configurations and logins name it
 * @param host     its host, which its certificate must name
 * @param port     its port
 * @param database the database a session logs into
 */
public record ReferenceEndpoint(String name, String host, int port, String database) {
}
