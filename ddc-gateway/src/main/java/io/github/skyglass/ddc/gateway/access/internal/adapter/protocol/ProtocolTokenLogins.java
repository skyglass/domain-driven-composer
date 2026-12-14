package io.github.skyglass.ddc.gateway.access.internal.adapter.protocol;

import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.stereotype.Component;

import io.github.skyglass.ddc.database.spi.TokenAdmission;
import io.github.skyglass.ddc.database.spi.PasswordAdmission;
import io.github.skyglass.ddc.database.spi.TokenLogins;
import io.github.skyglass.ddc.gateway.access.application.service.ClientAuthorizerUseCase;
import io.github.skyglass.ddc.gateway.access.application.service.RepeatedRefusalAlerterUseCase;
import io.github.skyglass.ddc.gateway.access.application.service.TokenLoginAdmitterUseCase;

/** The token logins that the database protocol's sessions ask for: each one goes to the token login admitter. */
@PrimaryAdapter
@Component
class ProtocolTokenLogins implements TokenLogins {
    private final TokenLoginAdmitterUseCase admitter;
    private final ClientAuthorizerUseCase authorizer;
    private final RepeatedRefusalAlerterUseCase alerter;

    ProtocolTokenLogins(final TokenLoginAdmitterUseCase admitter, final ClientAuthorizerUseCase authorizer,
            final RepeatedRefusalAlerterUseCase alerter) {
        this.admitter = admitter;
        this.authorizer = authorizer;
        this.alerter = alerter;
    }

    @Override
    public PasswordAdmission admitPasswordLogin(final String user) {
        final PasswordAdmission admission = this.authorizer.admitPasswordLogin(user);
        if (admission instanceof PasswordAdmission.Refused) {
            this.alerter.refused(user);
        }
        return admission;
    }

    @Override
    public TokenAdmission admit(final String user, final String password) {
        return alerted(user, this.admitter.admit(user, password));
    }

    @Override
    public TokenAdmission admitAccessToken(final String user, final String token) {
        return alerted(user, this.admitter.admitAccessToken(user, token));
    }

    @Override
    public TokenAdmission admitClientSecret(final String clientId, final String secret) {
        return alerted(clientId, this.admitter.admitClientSecret(clientId, secret));
    }

    /** Every refused login counts toward the alert on a client refused again and again, whatever refused it. */
    private TokenAdmission alerted(final String client, final TokenAdmission admission) {
        if (admission instanceof TokenAdmission.Refused) {
            this.alerter.refused(client);
        }
        return admission;
    }
}
