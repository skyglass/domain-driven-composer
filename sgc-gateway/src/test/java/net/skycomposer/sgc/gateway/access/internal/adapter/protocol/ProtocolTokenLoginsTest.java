package net.skycomposer.sgc.gateway.access.internal.adapter.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.database.spi.PasswordAdmission;
import net.skycomposer.sgc.database.spi.TokenAdmission;
import net.skycomposer.sgc.gateway.access.application.service.ClientAuthorizerUseCase;
import net.skycomposer.sgc.gateway.access.application.service.RepeatedRefusalAlerterUseCase;
import net.skycomposer.sgc.gateway.access.application.service.TokenLoginAdmitterUseCase;

class ProtocolTokenLoginsTest {
    @Test
    void asksTheTokenLoginAdmitter() {
        final TokenLoginAdmitterUseCase admitter = mock(TokenLoginAdmitterUseCase.class);
        final TokenAdmission refused = new TokenAdmission.Refused("E-SGC-34: refused");
        when(admitter.admit("bank_app", "token")).thenReturn(refused);
        assertThat(new ProtocolTokenLogins(admitter, mock(ClientAuthorizerUseCase.class),
                mock(RepeatedRefusalAlerterUseCase.class)).admit("bank_app", "token")).isSameAs(refused);
    }

    @Test
    void asksTheTokenLoginAdmitterForAnAccessTokenOrAClientSecretByName() {
        final TokenLoginAdmitterUseCase admitter = mock(TokenLoginAdmitterUseCase.class);
        final TokenAdmission token = new TokenAdmission.Refused("E-SGC-34: token");
        final TokenAdmission secret = new TokenAdmission.Refused("E-SGC-34: secret");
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
        final PasswordAdmission refused = new PasswordAdmission.Refused("E-SGC-74: refused");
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
        when(admitter.admitAccessToken("bank_app", "eyJ")).thenReturn(new TokenAdmission.Refused("E-SGC-34: t"));
        when(admitter.admitClientSecret("bank-app", "s")).thenReturn(new TokenAdmission.Refused("E-SGC-34: s"));
        when(admitter.admit("bank_app", "p")).thenReturn(new TokenAdmission.Refused("E-SGC-34: p"));
        when(authorizer.admitPasswordLogin("ben")).thenReturn(new PasswordAdmission.Refused("E-SGC-74: b"));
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
