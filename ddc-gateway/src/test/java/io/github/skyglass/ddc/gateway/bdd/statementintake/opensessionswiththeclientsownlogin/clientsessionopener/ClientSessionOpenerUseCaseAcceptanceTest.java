package io.github.skyglass.ddc.gateway.bdd.statementintake.opensessionswiththeclientsownlogin.clientsessionopener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.util.Properties;

import org.springframework.context.ApplicationContext;

import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.github.skyglass.ddc.gateway.TestProtocolConnector;
import io.github.skyglass.ddc.gateway.bdd.statementintake.TellerDatabase;
import io.github.skyglass.ddc.gateway.bdd.statementintake.TellerSteps;
import io.github.skyglass.ddc.gateway.intake.application.service.ClientSessionOpenerUseCase;
import io.github.skyglass.ddc.gateway.intake.application.service.ProtocolSessionKeeperUseCase;
import io.github.skyglass.ddc.gateway.intake.domain.ProtocolSessions;
import io.github.skyglass.ddc.gateway.intake.internal.adapter.protocol.OwnProtocolInstance;
import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;

/**
 * The glue of {@code client-session-opener}: Rewind Bank's teller logs in through the gateway's protocol connector
 * with the PostgreSQL JDBC driver and its own password, which the gateway forwards to the database.
 */
public class ClientSessionOpenerUseCaseAcceptanceTest {
    private static final String REWIND_BANK = "rewind-bank";

    private final TellerDatabase teller;
    private final ClientSessionOpenerUseCase opener;
    private final ApplicationContext application;
    private OwnProtocolInstance ownCertificate;
    private Connection session;
    private SQLException refusal;

    ClientSessionOpenerUseCaseAcceptanceTest(final ClientSessionOpenerUseCase opener, final TellerSteps teller,
            final ApplicationContext application) {
        this.opener = opener;
        this.teller = teller.teller();
        this.application = application;
    }

    @After(order = 1)
    public void closeTheSession() throws Exception {
        if (this.session != null) {
            this.session.close();
        }
        if (this.ownCertificate != null) {
            this.ownCertificate.close();
        }
    }

    @Given("the gateway presents its own certificate instead of the database's")
    public void theGatewayPresentsItsOwnCertificate() {
        this.ownCertificate = new OwnProtocolInstance(this.application, new ProtocolSessionKeeperUseCase(
                new ProtocolSessions(10, Duration.ofSeconds(20)), Clock.systemUTC()),
                TestCertificateAuthority.gateways());
    }

    @Given("reference {string} names a host that the database's certificate does not name")
    public void referenceNamesAnUnverifiedHost(final String reference) {
        assertThat(this.opener.open(reference).host()).isEqualTo(TestProtocolConnector.UNVERIFIED_HOST);
    }

    // [at -> scn~statement-intake.client-session-opener-forwards-a-password-login~1]
    // [at -> scn~statement-intake.client-session-opener-refuses-channel-binding-to-the-gateways-own-certificate~1]
    @When("the teller logs in through the gateway with that password and channel binding {string}")
    public void theTellerLogsIn(final String channelBinding) throws SQLException {
        if (this.ownCertificate == null) {
            this.session = this.teller.throughTheGateway(REWIND_BANK, "&channelBinding=" + channelBinding);
            return;
        }
        try {
            this.session = this.teller.throughPort(this.ownCertificate.port(), REWIND_BANK,
                    OwnProtocolInstance.bothRoots(Path.of("target")), "&channelBinding=" + channelBinding);
        } catch (final SQLException refused) {
            this.refusal = refused;
        }
    }

    // [at -> scn~statement-intake.client-session-opener-refuses-a-wrong-password-as-the-database-does~1]
    @When("the teller logs in through the gateway with a wrong password")
    public void theTellerLogsInWithAWrongPassword() {
        final Properties login = new Properties();
        login.setProperty("user", TellerDatabase.ROLE);
        login.setProperty("password", "not-" + this.teller.password());
        this.refusal = catchThrowableOfType(SQLException.class, () -> java.sql.DriverManager
                .getConnection(TestProtocolConnector.jdbcUrl(REWIND_BANK, ""), login));
    }

    // [at -> scn~statement-intake.client-session-opener-refuses-a-reference-whose-certificate-cannot-be-verified~1]
    @When("the teller logs in through the gateway to database {string}")
    public void theTellerLogsInTo(final String database) {
        this.refusal = catchThrowableOfType(SQLException.class,
                () -> this.teller.throughTheGateway(database, "").close());
    }

    @Then("the session runs as {string} on the reference database")
    public void theSessionRunsAs(final String role) throws SQLException {
        try (Statement statement = this.session.createStatement();
                ResultSet user = statement.executeQuery("SELECT current_user")) {
            user.next();
            assertThat(user.getString(1)).isEqualTo(role);
        }
    }

    @Then("the login is refused with an error code whose mitigation names channel_binding=disable and token logins")
    public void theLoginIsRefusedForTheChannelBinding() {
        assertThat((Throwable) this.refusal).isNotNull();
        assertThat(this.refusal.getMessage()).contains("E-PG-9:").contains("channel_binding=disable")
                .contains("access token");
    }

    @Then("the login is refused with the database's answer to a wrong password, SQLSTATE {string}")
    public void theLoginIsRefusedAsByTheDatabase(final String sqlState) {
        assertThat((Throwable) this.refusal).isNotNull();
        assertThat(this.refusal.getSQLState()).isEqualTo(sqlState);
        assertThat(this.refusal.getMessage()).contains("password authentication failed for user \"teller\"");
    }

    @Then("the login is refused with an error code naming reference {string} and the mitigation to check its certificate")
    public void theLoginIsRefusedForTheCertificate(final String reference) {
        assertThat((Throwable) this.refusal).isNotNull();
        assertThat(this.refusal.getMessage()).contains("E-PG-2:").contains("reference '" + reference + "'")
                .contains("Check that the database's certificate");
    }
}
