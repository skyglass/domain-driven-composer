package io.github.skyglass.ddc.gateway.access.internal.adapter.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.database.spi.TokenAdmission;
import io.github.skyglass.ddc.gateway.access.application.service.TokenLoginAdmitterUseCase;

class ProtocolTokenLoginsTest {
    @Test
    void asksTheTokenLoginAdmitter() {
        final TokenLoginAdmitterUseCase admitter = mock(TokenLoginAdmitterUseCase.class);
        final TokenAdmission refused = new TokenAdmission.Refused("E-GW-34: refused");
        when(admitter.admit("bank_app", "token")).thenReturn(refused);
        assertThat(new ProtocolTokenLogins(admitter).admit("bank_app", "token")).isSameAs(refused);
    }

    @Test
    void asksTheTokenLoginAdmitterForAnAccessTokenOrAClientSecretByName() {
        final TokenLoginAdmitterUseCase admitter = mock(TokenLoginAdmitterUseCase.class);
        final TokenAdmission token = new TokenAdmission.Refused("E-GW-34: token");
        final TokenAdmission secret = new TokenAdmission.Refused("E-GW-34: secret");
        when(admitter.admitAccessToken("bank_app", "eyJ")).thenReturn(token);
        when(admitter.admitClientSecret("bank-app", "s")).thenReturn(secret);
        final ProtocolTokenLogins logins = new ProtocolTokenLogins(admitter);
        assertThat(logins.admitAccessToken("bank_app", "eyJ")).isSameAs(token);
        assertThat(logins.admitClientSecret("bank-app", "s")).isSameAs(secret);
    }
}
