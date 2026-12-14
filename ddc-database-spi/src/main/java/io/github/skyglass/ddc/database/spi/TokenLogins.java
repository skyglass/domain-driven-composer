package io.github.skyglass.ddc.database.spi;

import io.github.skyglass.ddc.errors.ErrorMessage;

/** The gateway's admission of token logins, which a protocol session asks for each login of a token role (ADR-61). */
@FunctionalInterface
public interface TokenLogins {
    /**
     * @param user     the user the client's startup message names
     * @param password the password the client gave: its access token, or its client secret
     * @return the token to send to the database, or why the gateway refuses the login
     */
    TokenAdmission admit(String user, String password);

    /**
     * Admits a login that names its kind, as the gateway's own protocol does (ADR-152): the password is the client's
     * access token, whatever {@code ddc.gateway.protocol.password-logins} says.
     *
     * @param user  the role the client logs in as
     * @param token the client's access token
     * @return the token to send to the database, or why the gateway refuses the login
     */
    default TokenAdmission admitAccessToken(final String user, final String token) {
        return refused("access token");
    }

    /**
     * Admits a login with a client's ID and secret, which the gateway exchanges for the client's token, the client ID
     * being the role (ADR-152).
     *
     * @param clientId the client's ID, which is also its role
     * @param secret   the client's secret
     * @return the token to send to the database, or why the gateway refuses the login
     */
    default TokenAdmission admitClientSecret(final String clientId, final String secret) {
        return refused("client secret");
    }

    /**
     * Admits a password login that the plugin relays to the database unchanged: the client's account must be enabled
     * at the identity provider and hold the gateway's client role (ADR-145).
     *
     * @param user the role the client logs in as
     * @return whether the login may go on, and the end of its session
     */
    default PasswordAdmission admitPasswordLogin(final String user) {
        return PasswordAdmission.admitted();
    }

    private static TokenAdmission refused(final String kind) {
        return new TokenAdmission.Refused(ErrorMessage.error("E-SPI-3")
                .message("This gateway admits no {{kind}} logins.", kind)
                .mitigation("Log in with the role's database password, or ask the operator to configure the identity provider.")
                .toString());
    }
}
