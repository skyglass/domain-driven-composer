package io.github.skyglass.ddc.gateway.bdd.statementintake;

import io.github.skyglass.ddc.database.spi.TokenAdmission;
import io.github.skyglass.ddc.database.spi.TokenLogins;
import io.github.skyglass.ddc.gateway.access.application.service.TokenLoginAdmitterUseCase;

/**
 * The realm's admission of token logins, as the gateway's own adapter passes it to a protocol.
 *
 * @param admitter the admission of the scenario's stand-in realm
 */
public record StandInTokenLogins(TokenLoginAdmitterUseCase admitter) implements TokenLogins {
    @Override
    public TokenAdmission admit(final String user, final String password) {
        return this.admitter.admit(user, password);
    }

    @Override
    public TokenAdmission admitAccessToken(final String user, final String accessToken) {
        return this.admitter.admitAccessToken(user, accessToken);
    }

    @Override
    public TokenAdmission admitClientSecret(final String clientId, final String clientSecret) {
        return this.admitter.admitClientSecret(clientId, clientSecret);
    }
}
