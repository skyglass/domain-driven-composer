package io.github.skyglass.fixtures.hexagonal.sample.domain;

import java.sql.Connection;

/** A domain class that reaches JDBC, which ADR-20 forbids. */
public class DomainUsingJdbc {
    /** @return the connection the domain must not know */
    public Connection connection() {
        return null;
    }
}
