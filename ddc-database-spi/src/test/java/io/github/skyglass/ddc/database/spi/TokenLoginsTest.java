package io.github.skyglass.ddc.database.spi;

import static org.assertj.core.api.Assertions.assertThat;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

/** A protocol session that admits no token logins, and the outcomes of a forwarded login. */
class TokenLoginsTest {
    @Test
    void aSessionWithoutTokenLoginsRefusesThemWithAMitigation() {
        final InvocationHandler defaults = InvocationHandler::invokeDefault;
        final ProtocolSession session = (ProtocolSession) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { ProtocolSession.class }, defaults);
        final TokenAdmission admission = session.admitTokenLogin("bank_app", "token");
        assertThat(admission).isInstanceOfSatisfying(TokenAdmission.Refused.class, refused -> assertThat(
                refused.message()).startsWith("E-SPI-1").contains("database password"));
    }

    @Test
    void aForwardedLoginEndsItsSessionOnlyWhenTheGatewaySays() {
        assertThat(ForwardedLogin.admitted().accepted()).isTrue();
        assertThat(ForwardedLogin.refused().accepted()).isFalse();
        assertThat(ForwardedLogin.admitted().sessionEnd()).isNotDone();
    }
}
