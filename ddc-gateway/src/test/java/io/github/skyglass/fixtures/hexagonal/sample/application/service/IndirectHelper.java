package io.github.skyglass.fixtures.hexagonal.sample.application.service;

import java.sql.Connection;

/** A helper that reaches JDBC, so whatever uses it does too. */
public class IndirectHelper {
    /** @return the connection a use case must not reach */
    public Connection connection() {
        return null;
    }
}
