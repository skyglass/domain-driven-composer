package io.github.skyglass.ddc.gateway.bdd.access.clientauthorization.clientauthorizer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import io.github.skyglass.ddc.database.spi.ForwardedLogin;
import io.github.skyglass.ddc.database.spi.ProtocolSession;
import io.github.skyglass.ddc.database.spi.ProtocolStreams;
import io.github.skyglass.ddc.database.spi.TokenAdmission;
import io.github.skyglass.ddc.database.spi.WireProtocolServer;
import io.github.skyglass.ddc.gateway.access.RecordingLog;
import io.github.skyglass.ddc.gateway.access.ScenarioLoginTimer;
import io.github.skyglass.ddc.gateway.access.StandInIdentityProvider;
import io.github.skyglass.ddc.gateway.access.application.service.ClientAuthorizerUseCase;
import io.github.skyglass.ddc.gateway.access.application.service.TokenLoginAdmitterUseCase;
import io.github.skyglass.ddc.gateway.access.domain.ClientAdmission;
import io.github.skyglass.ddc.gateway.access.domain.PasswordLogins;

/**
 * The glue of {@code client-authorizer}: the PostgreSQL plugin's login forwarder and the real use cases, on a
 * stand-in of the identity provider and a scripted database that asks for a SCRAM password (ADR-145). The real
 * Keycloak is proven by {@code ClientAuthorizationThroughTheGatewayIT}.
 */
public class ClientAuthorizerUseCaseAcceptanceTest {
    private static final int SASL = 10;
    private static final int AUTHENTICATION_OK = 0;

    private final ScenarioLoginTimer timer = new ScenarioLoginTimer(Instant.parse("2026-12-14T12:00:00Z"));
    private final StandInIdentityProvider realm = new StandInIdentityProvider(this.timer::now);
    private final List<String> operatorLog = new ArrayList<>();
    private ClientAdmission admission = ClientAdmission.ROLE;
    private ClientAuthorizerUseCase authorizer;
    private ByteArrayOutputStream clientSide = new ByteArrayOutputStream();
    private ByteArrayOutputStream databaseSide = new ByteArrayOutputStream();
    private ForwardedLogin login;
    private TokenAdmission tokenAdmission;
    private int ended;

    // [at -> scn~access.client-authorizer-admits-a-token-of-a-client-holding-the-role~1]
    // [at -> scn~access.client-authorizer-refuses-a-token-without-the-role~1]
    // [at -> scn~access.client-authorizer-admits-a-password-login-of-an-enabled-account~1]
    // [at -> scn~access.client-authorizer-refuses-a-password-login-of-a-disabled-account~1]
    // [at -> scn~access.client-authorizer-refuses-a-password-login-while-the-provider-is-down~1]
    // [at -> scn~access.client-authorizer-ends-a-disabled-accounts-password-session~1]
    // [at -> scn~access.client-authorizer-keeps-sessions-while-the-provider-is-down~1]
    // [at -> scn~access.client-authorizer-ends-a-renewed-session-without-the-role~1]
    // [at -> scn~access.client-authorizer-admits-everyone-without-admission~1]
    @Given("the identity provider admits clients that hold {string}")
    public void theIdentityProviderAdmitsClientsThatHold(final String role) {
        assertThat(role).isEqualTo(ClientAdmission.CLIENT_ROLE);
    }

    @Given("the installation turns the admission off with {string} set to {string}")
    public void theInstallationTurnsTheAdmissionOff(final String setting, final String value) {
        assertThat(setting).isEqualTo("ddc.gateway.protocol.admission");
        this.admission = ClientAdmission.of(value);
    }

    @Given("client {string} holds {string}")
    @Given("person {string} holds {string}")
    public void holds(final String name, final String role) {
        this.realm.secretOf(name);
        this.realm.grant(name, role);
    }

    @Given("client {string} does not hold {string}")
    public void doesNotHold(final String name, final String role) {
        this.realm.secretOf(name);
        this.realm.withdraw(name, role);
    }

    @Given("the administrator disabled ben's account at the identity provider")
    public void theAdministratorDisabledBen() {
        this.realm.disable("ben");
    }

    @Given("the identity provider cannot be asked")
    public void theIdentityProviderCannotBeAsked() {
        this.realm.unavailable(true);
    }

    @When("client {string} logs in with its access token")
    public void logsInWithItsAccessToken(final String client) {
        this.tokenAdmission = tokenAdmitter().admitAccessToken(client,
                this.realm.accessToken(client, java.util.Set.of(StandInIdentityProvider.DATABASE_SCOPE)));
    }

    @Given("client {string} is logged in with its client secret")
    public void isLoggedInWithItsClientSecret(final String client) {
        this.tokenAdmission = tokenAdmitter().admitClientSecret(client, this.realm.secretOf(client));
        assertThat(this.tokenAdmission).isInstanceOf(TokenAdmission.Admitted.class);
    }

    @When("the administrator takes {string} from client {string}")
    public void theAdministratorTakes(final String role, final String client) {
        this.realm.withdraw(client, role);
    }

    @When("the gateway renews the client's token")
    public void theGatewayRenewsTheClientsToken() {
        this.timer.pass(Duration.ofMinutes(5));
    }

    @Then("the session ends with an error code whose mitigation names ddc-gateway-client")
    public void theTokenSessionEnds() {
        final var sessionEnd = ((TokenAdmission.Admitted) this.tokenAdmission).sessionEnd();
        assertThat(sessionEnd).isCompletedWithValueMatching(message -> message.contains("E-DDC-80")
                && message.contains(ClientAdmission.CLIENT_ROLE));
    }

    @When("ben logs in with his database password")
    public void benLogsInWithHisDatabasePassword() throws IOException {
        this.clientSide = new ByteArrayOutputStream();
        this.databaseSide = new ByteArrayOutputStream();
        final ProtocolSession session = mock(ProtocolSession.class);
        when(session.admitPasswordLogin(anyString())).thenAnswer(call -> authorizer()
                .admitPasswordLogin(call.getArgument(0)));
        final ProtocolStreams client = new ProtocolStreams(new DataInputStream(new ByteArrayInputStream(new byte[0])),
                this.clientSide);
        final ByteArrayOutputStream answers = new ByteArrayOutputStream();
        answers.writeBytes(message('R', ByteBuffer.allocate(Integer.BYTES).putInt(AUTHENTICATION_OK).array()));
        answers.writeBytes(message('Z', new byte[] { 'I' }));
        final ByteArrayOutputStream refusalProbe = new ByteArrayOutputStream();
        refusalProbe.writeBytes(ByteBuffer.allocate(Integer.BYTES).putInt(SASL).array());
        refusalProbe.writeBytes("SCRAM-SHA-256".getBytes(StandardCharsets.US_ASCII));
        refusalProbe.write(0);
        refusalProbe.write(0);
        final boolean admitted = authorizerPeek();
        final ProtocolStreams database = new ProtocolStreams(new DataInputStream(new ByteArrayInputStream(admitted
                ? answers.toByteArray() : message('R', refusalProbe.toByteArray()))), this.databaseSide);
        this.login = postgresql().logins().forward(client, database, "ben", session);
    }

    @Given("ben is logged in with his database password")
    public void benIsLoggedIn() throws IOException {
        benLogsInWithHisDatabasePassword();
        assertThat(this.login.accepted()).isTrue();
    }

    @When("the instance checks the accounts of its open password sessions")
    public void theInstanceChecks() throws Exception {
        try {
            this.ended = authorizer().endRefusedPasswordSessions();
        } catch (final io.github.skyglass.ddc.identity.spi.IdentityProviderUnavailableException _) {
            this.ended = -1;
        }
    }

    @Then("the login is admitted")
    public void theLoginIsAdmitted() {
        if (this.login != null) {
            assertThat(this.login.accepted()).isTrue();
        } else {
            assertThat(this.tokenAdmission).isInstanceOf(TokenAdmission.Admitted.class);
        }
    }

    @Then("the login is refused with the answer of a wrong password, which does not say why")
    public void theLoginIsRefusedAsAWrongPassword() {
        final String answer;
        if (this.login != null) {
            assertThat(this.login.accepted()).isFalse();
            answer = this.clientSide.toString(StandardCharsets.UTF_8);
            assertThat(answer).contains("28P01").contains("E-DDC-74").contains("password authentication failed");
        } else {
            assertThat(this.tokenAdmission).isInstanceOf(TokenAdmission.Refused.class);
            answer = ((TokenAdmission.Refused) this.tokenAdmission).message();
            assertThat(answer).contains("E-DDC-34");
        }
        assertThat(answer).doesNotContain("disabled").doesNotContain(ClientAdmission.CLIENT_ROLE + " ")
                .doesNotContain("lacks");
    }

    @Then("the login never reached the database")
    public void theLoginNeverReachedTheDatabase() {
        assertThat(this.databaseSide.size()).isZero();
    }

    @Then("the login is refused with an error code whose mitigation says to log in again later")
    public void theLoginIsRefusedForNow() {
        assertThat(this.login.accepted()).isFalse();
        assertThat(this.clientSide.toString(StandardCharsets.UTF_8)).contains("E-DDC-75").contains("again later");
    }

    @Then("ben's session ends with an error code whose mitigation names ddc-gateway-client")
    public void bensSessionEnds() {
        assertThat(this.ended).isEqualTo(1);
        assertThat(this.login.sessionEnd()).isCompletedWithValueMatching(message -> message.contains("E-DDC-76")
                && message.contains(ClientAdmission.CLIENT_ROLE));
    }

    @Then("checking again ends nothing more")
    public void checkingAgainEndsNothingMore() throws Exception {
        assertThat(authorizer().endRefusedPasswordSessions()).isZero();
    }

    @Then("ben's session stays open")
    public void bensSessionStaysOpen() {
        assertThat(this.ended).isEqualTo(-1);
        assertThat(this.login.sessionEnd()).isNotDone();
    }

    private boolean authorizerPeek() {
        try {
            return this.admission == ClientAdmission.NONE || this.realm.account("ben")
                    .map(account -> account.enabled() && account.roles().contains(ClientAdmission.CLIENT_ROLE))
                    .orElse(false);
        } catch (final io.github.skyglass.ddc.identity.spi.IdentityProviderUnavailableException _) {
            return false;
        }
    }

    private ClientAuthorizerUseCase authorizer() {
        if (this.authorizer == null) {
            this.authorizer = new ClientAuthorizerUseCase(this.realm, this.admission,
                    new RecordingLog(this.operatorLog));
        }
        return this.authorizer;
    }

    private TokenLoginAdmitterUseCase tokenAdmitter() {
        return new TokenLoginAdmitterUseCase(this.realm, this.realm, PasswordLogins.POSTGRESQL, this.timer,
                new RecordingLog(this.operatorLog), this.admission);
    }

    private static byte[] message(final char type, final byte[] body) {
        return ByteBuffer.allocate(1 + Integer.BYTES + body.length).put((byte) type).putInt(Integer.BYTES + body.length)
                .put(body).array();
    }

    private static WireProtocolServer postgresql() {
        return ServiceLoader.load(WireProtocolServer.class).stream().map(ServiceLoader.Provider::get)
                .filter(plugin -> "postgresql".equals(plugin.name())).findFirst().orElseThrow();
    }
}
