package io.github.skyglass.ddc.gateway.intake.application.service;

import java.util.Objects;

import io.github.skyglass.ddc.gateway.Secret;

/**
 * A client's login to the gateway's WebSocket protocol (ADR-152): the protocol version it speaks, the database it
 * names, its own credentials, and what the client says about itself.
 *
 * @param protocolVersion the protocol version the client speaks
 * @param database        the database the login names, a reference's name; the default reference when blank
 * @param credentials     the client's own login
 * @param client          the client's name and version and its driver's name, as the client gives them
 */
public record NeutralLogin(int protocolVersion, String database, Credentials credentials, ClientDetails client) {
    /** Refuses a login without credentials or client details. */
    public NeutralLogin {
        Objects.requireNonNull(credentials, "credentials");
        Objects.requireNonNull(client, "client");
        database = database == null ? "" : database;
    }

    /** The client's own login, which the gateway forwards and never keeps (ADR-58). */
    public sealed interface Credentials {
        /** @return the role the session runs as */
        String role();

        /** @return the kind the login meters count: {@code password}, {@code token}, or {@code client-secret} */
        String kind();
    }

    /**
     * The role's database password, which the database checks.
     *
     * @param role     the role
     * @param password the role's password
     */
    public record DatabasePassword(String role, Secret password) implements Credentials {
        @Override
        public String kind() {
            return "password";
        }

        @Override
        public String toString() {
            return "DatabasePassword[role=" + this.role + "]";
        }
    }

    /**
     * The client's access token, which the identity provider checks before the database does (ADR-61).
     *
     * @param role  the role
     * @param token the client's access token
     */
    public record AccessToken(String role, Secret token) implements Credentials {
        @Override
        public String kind() {
            return "token";
        }

        @Override
        public String toString() {
            return "AccessToken[role=" + this.role + "]";
        }
    }

    /**
     * The client's ID and secret, which the gateway exchanges for the client's token; the client ID is the role.
     *
     * @param role   the client's ID
     * @param secret the client's secret
     */
    public record ClientSecret(String role, Secret secret) implements Credentials {
        @Override
        public String kind() {
            return "client-secret";
        }

        @Override
        public String toString() {
            return "ClientSecret[role=" + this.role + "]";
        }
    }

    /**
     * What the client says about itself, for the operator's log.
     *
     * @param name    the client's name
     * @param version the client's version
     * @param driver  the name of its driver
     */
    public record ClientDetails(String name, String version, String driver) {
        /** The value of a detail the client did not send. */
        public static final String UNKNOWN = "unknown";

        /** Keeps a missing detail as {@code unknown}. */
        public ClientDetails {
            name = known(name);
            version = known(version);
            driver = known(driver);
        }

        private static String known(final String detail) {
            return detail == null || detail.isBlank() ? UNKNOWN : detail;
        }
    }
}
