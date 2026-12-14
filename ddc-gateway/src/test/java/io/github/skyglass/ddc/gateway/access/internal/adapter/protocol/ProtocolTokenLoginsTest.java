package io.github.skyglass.ddc.gateway.access.internal.adapter.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.database.spi.PasswordAdmission;
import io.github.skyglass.ddc.database.spi.TokenAdmission;
import io.github.skyglass.ddc.gateway.access.application.service.ClientAuthorizerUseCase;
import io.github.skyglass.ddc.gateway.access.application.service.RepeatedRefusalAlerterUseCase;
import io.github.skyglass.ddc.gateway.access.application.service.TokenLoginAdmitterUseCase;

class ProtocolTokenLoginsTest {
    @Test
    void asksTheTokenLoginAdmitter() {
        final TokenLoginAdmitterUseCase admitter = mock(TokenLoginAdmitterUseCase.class);
        final TokenAdmission refused = new TokenAdmission.Refused("E-DDC-34: refused");
        when(admitter.admit("bank_app", "token")).thenReturn(refused);
        assertThat(new ProtocolTokenLogins(admitter, mock(ClientAuthorizerUseCase.class),
                mock(RepeatedRefusalAlerterUseCase.class)).admit("bank_app", "token")).isSameAs(refused);
    }

    @Test
    void asksTheTokenLoginAdmitterForAnAccessTokenOrAClientSecretByName() {
        final TokenLoginAdmitterUseCase admitter = mock(TokenLoginAdmitterUseCase.class);
        final TokenAdmission token = new TokenAdmission.Refused("E-DDC-34: token");
        final TokenAdmission secret = new TokenAdmission.Refused("E-DDC-34: secret");
        when(admitter.admitAccessToken("bank_app", "eyJ")).thenReturn(token);
        when(admitter.admitClientSecret("bank-app", "s")).thenReturn(secret);
        final ProtocolTokenLogins logins = new ProtocolTokenLogins(admitter, mock(ClientAuthorizerUseCase.class),
                mock(RepeatedRefusalAlerterUseCase.class));
        assertThat(logins.admitAccessToken("bank_app", "eyJ")).isSameAs(token);
        assertThat(logins.admitClientSecret("bank-app", "s")).isSameAs(secret);
    }

    @Test
    void asksTheClientAuthorizerForAPasswordLogin() {
        final ClientAuthorizerUseCase authorizer = mock(ClientAuthorizerUseCase.class);
        final PasswordAdmission refused = new PasswordAdmission.Refused("E-DDC-74: refused");
        when(authorizer.admitPasswordLogin("ben")).thenReturn(refused);
        assertThat(new ProtocolTokenLogins(mock(TokenLoginAdmitterUseCase.class), authorizer,
                mock(RepeatedRefusalAlerterUseCase.class)).admitPasswordLogin("ben"))
                .isSameAs(refused);
    }

    // [utest -> dsn~postgresql-authorizes-keycloak-admits~1]
    @Test
    void countsEveryRefusedLoginTowardTheAlert() {
        final TokenLoginAdmitterUseCase admitter = mock(TokenLoginAdmitterUseCase.class);
        final ClientAuthorizerUseCase authorizer = mock(ClientAuthorizerUseCase.class);
        final RepeatedRefusalAlerterUseCase alerter = mock(RepeatedRefusalAlerterUseCase.class);
        when(admitter.admitAccessToken("bank_app", "eyJ")).thenReturn(new TokenAdmission.Refused("E-DDC-34: t"));
        when(admitter.admitClientSecret("bank-app", "s")).thenReturn(new TokenAdmission.Refused("E-DDC-34: s"));
        when(admitter.admit("bank_app", "p")).thenReturn(new TokenAdmission.Refused("E-DDC-34: p"));
        when(authorizer.admitPasswordLogin("ben")).thenReturn(new PasswordAdmission.Refused("E-DDC-74: b"));
        when(authorizer.admitPasswordLogin("ann")).thenReturn(PasswordAdmission.admitted());
        final ProtocolTokenLogins logins = new ProtocolTokenLogins(admitter, authorizer, alerter);
        logins.admitAccessToken("bank_app", "eyJ");
        logins.admitClientSecret("bank-app", "s");
        logins.admit("bank_app", "p");
        logins.admitPasswordLogin("ben");
        logins.admitPasswordLogin("ann");
        verify(alerter, times(2)).refused("bank_app");
        verify(alerter).refused("bank-app");
        verify(alerter).refused("ben");
        verifyNoMoreInteractions(alerter);
    }
}
