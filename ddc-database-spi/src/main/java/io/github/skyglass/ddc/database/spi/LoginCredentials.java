package io.github.skyglass.ddc.database.spi;

import java.util.Objects;

import io.github.skyglass.ddc.identity.spi.AccessToken;

/** A client's own login, which a provider forwards to its database; it never shows its secret (ADR-136). */
public sealed interface LoginCredentials {
    /** @return the database role the client logs in as */
    String user();

    /**
     * A login with the role's password, which the database checks.
     *
     * @param user     the role
     * @param password the password, shown as {@code ***}
     */
    record Password(String user, DatabasePassword password) implements LoginCredentials {
        /** Checks that both parts are there. */
        public Password {
            Objects.requireNonNull(user, "user must not be null");
            Objects.requireNonNull(password, "password must not be null");
        }

        /**
         * @param user     the role
         * @param password the password; the login keeps its own copy
         */
        public Password(final String user, final char[] password) {
            this(user, DatabasePassword.of(password));
        }
    }

    /**
     * A login with the client's OpenID access token, which the database validates (ADR-164).
     *
     * @param user  the role
     * @param token the token, shown as {@code ***}
     */
    record Token(String user, AccessToken token) implements LoginCredentials {
        /** Checks that both parts are there. */
        public Token {
            Objects.requireNonNull(user, "user must not be null");
            Objects.requireNonNull(token, "token must not be null");
        }
    }
}
