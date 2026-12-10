package io.github.skyglass.ddc.gateway.access.internal.adapter.protocol;

import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.stereotype.Component;

import io.github.skyglass.ddc.database.spi.TokenAdmission;
import io.github.skyglass.ddc.database.spi.TokenLogins;
import io.github.skyglass.ddc.gateway.access.application.service.TokenLoginAdmitterUseCase;

/** The token logins that the database protocol's sessions ask for: each one goes to the token login admitter. */
@PrimaryAdapter
@Component
class ProtocolTokenLogins implements TokenLogins {
    private final TokenLoginAdmitterUseCase admitter;

    ProtocolTokenLogins(final TokenLoginAdmitterUseCase admitter) {
        this.admitter = admitter;
    }

    @Override
    public TokenAdmission admit(final String user, final String password) {
        return this.admitter.admit(user, password);
    }

    @Override
    public TokenAdmission admitAccessToken(final String user, final String token) {
        return this.admitter.admitAccessToken(user, token);
    }

    @Override
    public TokenAdmission admitClientSecret(final String clientId, final String secret) {
        return this.admitter.admitClientSecret(clientId, secret);
    }
}
