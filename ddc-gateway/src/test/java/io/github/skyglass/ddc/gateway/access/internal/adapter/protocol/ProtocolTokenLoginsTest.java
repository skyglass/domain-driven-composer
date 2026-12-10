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
}
