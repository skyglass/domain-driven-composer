package io.github.skyglass.ddc.database.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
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
    void anAdmissionWithoutExplicitTokenLoginsRefusesThemWithAMitigation() {
        final TokenLogins logins = (user, password) -> new TokenAdmission.Refused("not asked");
        assertThat(logins.admitAccessToken("bank_app", "token")).isInstanceOfSatisfying(TokenAdmission.Refused.class,
                refused -> assertThat(refused.message()).startsWith("E-SPI-3"));
        assertThat(logins.admitClientSecret("bank-app", "secret")).isInstanceOfSatisfying(
                TokenAdmission.Refused.class, refused -> assertThat(refused.message()).startsWith("E-SPI-3"));
    }

    @Test
    void aSessionWithoutSchemasRefusesThemAsUnsupported() {
        final InvocationHandler defaults = InvocationHandler::invokeDefault;
        final ProviderSession session = (ProviderSession) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { ProviderSession.class }, defaults);
        assertThat(catchThrowableOfType(ProviderException.class, session::currentSchema).sqlState())
                .isEqualTo("0A000");
        assertThat(catchThrowableOfType(ProviderException.class, () -> session.setCurrentSchema("accounts")))
                .hasMessageStartingWith("E-SPI-4");
    }

    @Test
    void aForwardedLoginEndsItsSessionOnlyWhenTheGatewaySays() {
        assertThat(ForwardedLogin.admitted().accepted()).isTrue();
        assertThat(ForwardedLogin.refused().accepted()).isFalse();
        assertThat(ForwardedLogin.admitted().sessionEnd()).isNotDone();
    }
}
