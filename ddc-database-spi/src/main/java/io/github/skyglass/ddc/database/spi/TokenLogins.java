package io.github.skyglass.ddc.database.spi;

/** The gateway's admission of token logins, which a protocol session asks for each login of a token role (ADR-61). */
@FunctionalInterface
public interface TokenLogins {
    /**
     * @param user     the user the client's startup message names
     * @param password the password the client gave: its access token, or its client secret
     * @return the token to send to the database, or why the gateway refuses the login
     */
    TokenAdmission admit(String user, String password);
}
