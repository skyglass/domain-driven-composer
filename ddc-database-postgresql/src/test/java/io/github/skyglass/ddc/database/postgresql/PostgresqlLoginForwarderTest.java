package io.github.skyglass.ddc.database.postgresql;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The database's refusal of a password login, as the client gets it. */
class PostgresqlLoginForwarderTest {
    // [utest -> dsn~database-certificate-at-the-gateway~1]
    @Test
    void namesTheFixWhenPostgresqlRefusesTheChannelBinding() {
        final PostgresqlMessage refused = PostgresqlLoginForwarder.refusedLogin(
                PostgresqlMessage.error("FATAL", "08P01", "SCRAM channel binding check failed"));
        assertThat(refused.errorField('C')).isEqualTo("08P01");
        assertThat(refused.errorField('M')).startsWith("E-PG-9: PostgreSQL refused the login's channel binding")
                .contains("SCRAM channel binding check failed", "channel_binding=disable", "access token");
    }

    @Test
    void namesTheFixWithTheLoginsSqlstateWhenTheRefusalHasNone() {
        final PostgresqlMessage refused = PostgresqlLoginForwarder.refusedLogin(new PostgresqlMessage('E',
                new byte[] { 'M', 'c', 'h', 'a', 'n', 'n', 'e', 'l', ' ', 'b', 'i', 'n', 'd', 'i', 'n', 'g', 0, 0 }));
        assertThat(refused.errorField('C')).isEqualTo("28000");
    }

    @Test
    void passesAnyOtherRefusalOnUnchanged() {
        final PostgresqlMessage wrongPassword = PostgresqlMessage.error("FATAL", "28P01",
                "password authentication failed for user \"teller\"");
        assertThat(PostgresqlLoginForwarder.refusedLogin(wrongPassword)).isSameAs(wrongPassword);
    }
}
