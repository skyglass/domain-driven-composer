package io.github.skyglass.ddc.gateway.bdd.access.loginwithanopenidtoken.tokenloginadmitter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.UUID;

import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.github.skyglass.ddc.database.spi.ForwardedLogin;
import io.github.skyglass.ddc.database.spi.ProtocolSession;
import io.github.skyglass.ddc.database.spi.ProtocolStreams;
import io.github.skyglass.ddc.database.spi.WireProtocolServer;
import io.github.skyglass.ddc.gateway.access.RecordingLog;
import io.github.skyglass.ddc.gateway.access.ScenarioLoginTimer;
import io.github.skyglass.ddc.gateway.access.StandInIdentityProvider;
import io.github.skyglass.ddc.gateway.access.application.service.TokenLoginAdmitterUseCase;
import io.github.skyglass.ddc.gateway.access.domain.ClientAdmission;
import io.github.skyglass.ddc.gateway.access.domain.PasswordLogins;
import io.github.skyglass.ddc.gateway.bdd.statementintake.TellerDatabase;

/**
 * The glue of {@code token-login-admitter}: the PostgreSQL plugin's login forwarder and the real use case, on a
 * stand-in of the realm and a stand-in of PostgreSQL's token check, with a clock the scenario moves (ADR-61). A
 * password login runs through the gateway's protocol connector on the shared PostgreSQL. The real Keycloak and
 * PostgreSQL with its validator are proven by {@code TokenLoginThroughTheGatewayIT}.
 */
public class TokenLoginAdmitterUseCaseAcceptanceTest {
    private static final String REWIND_BANK = "rewind-bank";

    private final ScenarioLoginTimer timer = new ScenarioLoginTimer(Instant.parse("2026-12-10T12:00:00Z"));
    private final StandInIdentityProvider realm = new StandInIdentityProvider(this.timer::now);
    private final StandInDatabase database = new StandInDatabase(this.realm, this.timer::now);
    private final TellerDatabase dba = new TellerDatabase();
    private final List<String> operatorLog = new ArrayList<>();
    private final ByteArrayOutputStream clientSide = new ByteArrayOutputStream();
    private PasswordLogins passwordLogins = PasswordLogins.POSTGRESQL;
    private ClientAdmission admission = ClientAdmission.NONE;
    private String refreshToken;
    private ForwardedLogin login;
    private String unmappedSubject;
    private String passwordRole;
    private Connection session;

    @After
    public void dropThePasswordRole() throws SQLException {
        if (this.session != null) {
            this.session.close();
        }
        if (this.passwordRole != null) {
            this.dba.dropRole(this.passwordRole);
        }
    }

    @Given("the DBA lets the roles {string} and {string} log in with tokens of the realm {string} and the scope {string}")
    public void theDbaLetsTheRolesLogInWithTokens(final String first, final String second, final String realmName,
            final String scope) {
        assertThat(scope).isEqualTo(StandInIdentityProvider.DATABASE_SCOPE);
        this.database.letLogInWithTokens(first);
        this.database.letLogInWithTokens(second);
    }

    @Given("the DBA mapped the subject of client {string} to role {string} and of client {string} to role {string}")
    public void theDbaMappedTheSubjects(final String firstClient, final String firstRole, final String secondClient,
            final String secondRole) {
        this.database.map(this.realm.subjectOf(firstClient), firstRole);
        this.database.map(this.realm.subjectOf(secondClient), secondRole);
    }

    @Given("the DBA lets the role {string} log in with its database password")
    public void theDbaLetsTheRoleLogInWithItsPassword(final String role) {
        this.passwordRole = role;
        this.dba.createLoginRole(role);
    }

    @Given("the installation sets {string} to {string}")
    public void theInstallationSets(final String setting, final String value) {
        assertThat(setting).isEqualTo("ddc.gateway.protocol.password-logins");
        this.passwordLogins = PasswordLogins.of(value);
    }

    @Given("client {string} logged in through the gateway as {string} with an access token that expires in {int} seconds")
    public void clientLoggedInWithAShortToken(final String client, final String role, final int seconds)
            throws IOException {
        this.realm.issueTokensFor(Duration.ofSeconds(seconds));
        logIn(role, this.realm.accessToken(client, Set.of(StandInIdentityProvider.DATABASE_SCOPE)));
        assertThat(this.login.accepted()).isTrue();
    }

    @Given("client {string} logged in through the gateway with its client secret, and its first token expires in {int} seconds")
    public void clientLoggedInWithItsSecret(final String client, final int seconds) throws IOException {
        this.realm.issueTokensFor(Duration.ofSeconds(seconds));
        logIn(client, this.realm.secretOf(client));
        assertThat(this.login.accepted()).isTrue();
    }

    // [at -> scn~access.token-login-admitter-admits-a-valid-token~1]
    @When("client {string} logs in through the gateway as {string} with its access token as the password")
    public void clientLogsInWithItsToken(final String client, final String role) throws IOException {
        logIn(role, this.realm.accessToken(client, Set.of(StandInIdentityProvider.DATABASE_SCOPE)));
    }

    // [at -> scn~access.token-login-admitter-refuses-an-expired-token~1]
    @When("client {string} logs in through the gateway as {string} with an expired access token as the password")
    public void clientLogsInWithAnExpiredToken(final String client, final String role) throws IOException {
        this.realm.issueTokensFor(Duration.ofMinutes(1));
        final String token = this.realm.accessToken(client, Set.of(StandInIdentityProvider.DATABASE_SCOPE));
        this.timer.pass(Duration.ofMinutes(2));
        logIn(role, token);
    }

    // [at -> scn~access.token-login-admitter-refuses-a-token-without-the-database-scope~1]
    @When("client {string} logs in through the gateway as {string} with an access token without the scope {string}")
    public void clientLogsInWithoutTheScope(final String client, final String role, final String scope)
            throws IOException {
        assertThat(scope).isEqualTo(StandInIdentityProvider.DATABASE_SCOPE);
        logIn(role, this.realm.accessToken(client, Set.of()));
    }

    // [at -> scn~access.token-login-admitter-refuses-an-unmapped-subject~1]
    @When("a client logs in through the gateway as {string} with a valid access token of a subject the DBA did not map")
    public void aClientLogsInAsAnUnmappedSubject(final String role) throws IOException {
        this.unmappedSubject = "unmapped-" + UUID.randomUUID();
        logIn(role, this.realm.accessTokenOfSubject(this.unmappedSubject));
    }

    // [at -> scn~access.token-login-admitter-relays-a-database-password-login~1]
    @When("{word} logs in through the gateway as {string} with his database password")
    public void someoneLogsInWithAPassword(final String person, final String role) throws SQLException {
        this.session = this.dba.throughTheGateway(role, REWIND_BANK, "&channelBinding=require");
    }

    // [at -> scn~access.token-login-admitter-exchanges-a-client-secret~1]
    @When("client {string} logs in through the gateway as {string} with its client secret as the password")
    public void clientLogsInWithItsSecret(final String client, final String role) throws IOException {
        logIn(role, this.realm.secretOf(client));
    }

    // [at -> scn~access.token-login-admitter-refuses-every-failed-client-secret-like-a-wrong-password~1]
    @When("client {string} logs in through the gateway with a wrong secret")
    public void clientLogsInWithAWrongSecret(final String client) throws IOException {
        this.realm.secretOf(client);
        logIn(client, "wrong-" + client);
    }

    @When("client {string}, which the realm does not know, logs in through the gateway")
    public void anUnknownClientLogsIn(final String client) throws IOException {
        logIn(client, "a-secret-of-" + client);
    }

    @When("client {string}, which the administrator disabled, logs in with its secret")
    public void aDisabledClientLogsIn(final String client) throws IOException {
        final String secret = this.realm.secretOf(client);
        this.realm.disable(client);
        logIn(client, secret);
    }

    @Then("the login is refused with SQLSTATE {string} and {string}, which does not say why")
    public void theLoginIsRefusedLikeAWrongPassword(final String sqlState, final String text) {
        assertThat(this.login.accepted()).isFalse();
        assertThat(this.database.receivedAToken()).isFalse();
        assertThat(clientAnswer()).contains("\u0000C" + sqlState + "\u0000").contains(text)
                .doesNotContain("disabled").doesNotContain("unknown").doesNotContain("refused client");
    }

    @Then("the gateway's log names the client and why it was refused, but not the secret")
    public void theLogNamesTheClientAndTheReason() {
        assertThat(this.operatorLog).anySatisfy(entry -> assertThat(entry).contains("E-IDP-4")
                .containsAnyOf("payments_feed", "bank_app"));
        this.operatorLog.forEach(entry -> assertThat(entry).doesNotContain("wrong-payments_feed")
                .doesNotContain("a-secret-of-").doesNotContain(this.realm.secretOf("payments_feed")));
    }

    // [at -> scn~access.token-login-admitter-ends-the-session-of-a-client-disabled-at-its-renewal~1]
    @When("the administrator disables client {string} and the first token expires")
    public void theAdministratorDisablesTheClient(final String client) {
        this.realm.disable(client);
        this.timer.pass(Duration.ofSeconds(5));
    }

    @Then("the gateway ends the session with an error code whose mitigation names the client's secret and its account")
    public void theGatewayEndsTheDisabledClientsSession() {
        assertThat(this.login.sessionEnd()).isCompletedWithValueMatching(message -> message.contains("E-DDC-36")
                && message.contains("enabled in the identity provider") && message.contains("secret"));
    }

    @Given("the DBA mapped the subject of person {string} to role {string}")
    public void theDbaMappedThePerson(final String person, final String role) {
        this.database.letLogInWithTokens(role);
        this.database.map(this.realm.subjectOf(person), role);
    }

    @Given("the identity provider rotates refresh tokens, and its access tokens expire in {int} seconds")
    public void theProviderRotatesRefreshTokens(final int seconds) {
        this.realm.rotateRefreshTokens(true);
        this.realm.issueTokensFor(Duration.ofSeconds(seconds));
    }

    @Given("the identity provider's access tokens expire in {int} seconds")
    public void theProvidersTokensExpireIn(final int seconds) {
        this.realm.issueTokensFor(Duration.ofSeconds(seconds));
    }

    @Given("{string} logged in through the gateway as {string} with her refresh token")
    public void thePersonLoggedInWithHerRefreshToken(final String person, final String role) throws IOException {
        logInWithARefreshToken(person, role);
        assertThat(this.login.accepted()).isTrue();
    }

    @Given("aria logged out of the identity provider")
    public void ariaLoggedOut() {
        this.refreshToken = this.realm.refreshToken("aria");
        this.realm.logOut("aria");
    }

    @Given("the administrator disabled aria's account")
    public void ariasAccountIsDisabled() {
        this.realm.disable("aria");
    }

    @Given("aria's account lacks {string}")
    public void ariasAccountLacksTheRole(final String role) {
        assertThat(role).isEqualTo(ClientAdmission.CLIENT_ROLE);
        this.admission = ClientAdmission.ROLE;
    }

    // [at -> scn~access.token-login-admitter-exchanges-a-refresh-token~1]
    // [at -> scn~access.token-login-admitter-refuses-every-failed-refresh-token-like-a-wrong-password~1]
    @When("{string} logs in through the gateway as {string} with her refresh token as the password")
    public void thePersonLogsInWithHerRefreshToken(final String person, final String role) throws IOException {
        logInWithARefreshToken(person, role);
    }

    // [at -> scn~access.token-login-admitter-renews-with-the-newest-refresh-token~1]
    @When("her access token is renewed twice")
    public void herAccessTokenIsRenewedTwice() {
        this.timer.pass(Duration.ofSeconds(5));
        this.timer.pass(Duration.ofSeconds(5));
    }

    // [at -> scn~access.token-login-admitter-ends-a-refresh-token-session-the-provider-refuses~1]
    @When("aria logs out of the identity provider and her access token is due for renewal")
    public void ariaLogsOutBeforeTheRenewal() {
        this.realm.logOut("aria");
        this.timer.pass(Duration.ofSeconds(5));
    }

    // [at -> scn~access.token-login-admitter-refuses-a-bound-refresh-token~1]
    @When("{string} logs in through the gateway as {string} with a refresh token bound with DPoP to her tool's key")
    public void thePersonLogsInWithABoundRefreshToken(final String person, final String role) throws IOException {
        this.refreshToken = this.realm.boundRefreshToken();
        logIn(role, this.refreshToken);
    }

    @Then("the refresh token reached neither the database nor the gateway's log")
    public void theRefreshTokenStayedInTheSession() {
        assertThat(this.database.receivedAToken()).isTrue();
        assertThat(this.database.received(this.refreshToken)).isFalse();
        this.operatorLog.forEach(entry -> assertThat(entry).doesNotContain(this.refreshToken));
        assertThat(clientAnswer()).doesNotContain(this.refreshToken);
    }

    @Then("each renewal used the refresh token the one before returned, and the session still runs as {string}")
    public void eachRenewalUsedTheNewestRefreshToken(final String role) {
        final List<String> used = this.realm.refreshedWith();
        assertThat(used).hasSize(3).doesNotHaveDuplicates().startsWith(this.refreshToken);
        assertThat(this.login.sessionEnd()).isNotDone();
        assertThat(this.database.sessionRole()).contains(role);
    }

    @Then("the gateway's log names the role and why it was refused, but not the refresh token")
    public void theLogNamesTheRoleAndTheReason() {
        assertThat(this.operatorLog).anySatisfy(entry -> assertThat(entry).contains("aria")
                .containsAnyOf("E-IDP-13", ClientAdmission.CLIENT_ROLE));
        this.operatorLog.forEach(entry -> assertThat(entry).doesNotContain(this.refreshToken));
    }

    @Then("the gateway ends the session with an error code whose mitigation asks for a new refresh token")
    public void theGatewayEndsTheRefreshTokenSession() {
        assertThat(this.login.sessionEnd()).isCompletedWithValueMatching(message -> message.contains("E-DDC-83")
                && message.contains("new refresh token"));
    }

    @Then("the login is refused with an error code whose mitigation asks for a refresh token of a client without DPoP")
    public void theBoundRefreshTokenIsRefused() {
        assertThat(this.login.accepted()).isFalse();
        assertThat(clientAnswer()).contains("E-DDC-84").contains("DPoP").doesNotContain(this.refreshToken);
        assertThat(this.database.receivedAToken()).isFalse();
    }

    private void logInWithARefreshToken(final String person, final String role) throws IOException {
        if (this.refreshToken == null) {
            this.refreshToken = this.realm.refreshToken(person);
        }
        logIn(role, this.refreshToken);
    }

    // [at -> scn~access.token-login-admitter-ends-a-session-when-its-token-expires~1]
    @When("the token expires")
    public void theTokenExpires() {
        this.timer.pass(Duration.ofSeconds(5));
    }

    // [at -> scn~access.token-login-admitter-renews-a-client-secret-sessions-token~1]
    @When("the first token expires")
    public void theFirstTokenExpires() {
        this.timer.pass(Duration.ofSeconds(5));
    }

    @Then("the session runs as {string}")
    public void theSessionRunsAs(final String role) throws SQLException {
        if (this.session != null) {
            try (Statement statement = this.session.createStatement();
                    ResultSet user = statement.executeQuery("SELECT current_user")) {
                user.next();
                assertThat(user.getString(1)).isEqualTo(role);
            }
        } else {
            assertThat(this.login.accepted()).isTrue();
            assertThat(this.database.sessionRole()).contains(role);
        }
    }

    @Then("the login is refused with SQLSTATE {string} and an error code whose mitigation names the scope, the expiry, and the subject's mapping")
    public void theLoginIsRefused(final String sqlState) {
        assertThat(this.login.accepted()).isFalse();
        assertThat(this.database.sessionRole()).isEmpty();
        final String answer = clientAnswer();
        assertThat(answer).contains("\u0000C" + sqlState + "\u0000").containsPattern("E-(DDC|PG)-\\d+")
                .contains("scope ddc-database").contains("expired").contains("subject to the role");
    }

    @Then("the token never reaches the database")
    public void theTokenNeverReachesTheDatabase() {
        assertThat(this.database.receivedAToken()).isFalse();
    }

    @Then("the gateway's log names the subject for the DBA to map, and the client's answer does not")
    public void theLogNamesTheSubject() {
        assertThat(this.operatorLog).anySatisfy(entry -> assertThat(entry).contains("W-DDC-37")
                .contains(this.unmappedSubject).contains("pg_ident.conf"));
        assertThat(clientAnswer()).doesNotContain(this.unmappedSubject);
    }

    @Then("the gateway never saw the password, because SCRAM ran between the client and the database")
    public void theGatewayNeverSawThePassword() throws SQLException {
        assertThat(this.session.isValid(2)).isTrue();
        assertThat(this.realm.asked()).isZero();
    }

    @Then("neither the secret nor the token reached the client's side of the connection again")
    public void neitherTheSecretNorTheTokenReachedTheClient() {
        assertThat(clientAnswer()).doesNotContain(this.realm.secretOf("payments_feed")).doesNotContain("stand-in-token-");
    }

    @Then("the gateway ends the session with an error code whose mitigation tells a pool to keep its connections' lifetime below the token's")
    public void theGatewayEndsTheSession() {
        assertThat(this.login.sessionEnd()).isCompleted();
        assertThat(this.login.sessionEnd().join()).contains("E-DDC-35")
                .contains("connection pool's maximum connection lifetime below the token's lifetime");
    }

    @Then("the gateway has renewed the token with the client's secret, and the session still runs as {string}")
    public void theGatewayRenewedTheToken(final String role) {
        assertThat(this.realm.issuedForSecrets()).isGreaterThan(1);
        assertThat(this.login.sessionEnd()).isNotDone();
        assertThat(this.database.sessionRole()).contains(role);
    }

    private void logIn(final String role, final String password) throws IOException {
        final TokenLoginAdmitterUseCase admitter = new TokenLoginAdmitterUseCase(this.realm, this.realm,
                this.passwordLogins, this.timer, new RecordingLog(this.operatorLog), this.admission);
        final ProtocolSession protocolSession = mock(ProtocolSession.class);
        when(protocolSession.admitTokenLogin(anyString(), anyString()))
                .thenAnswer(call -> admitter.admit(call.getArgument(0), call.getArgument(1)));
        final ByteArrayOutputStream passwordMessage = new ByteArrayOutputStream();
        passwordMessage.writeBytes(password.getBytes(StandardCharsets.UTF_8));
        passwordMessage.write(0);
        final ProtocolStreams client = new ProtocolStreams(new DataInputStream(new ByteArrayInputStream(
                StandInDatabase.message('p', passwordMessage.toByteArray()))), this.clientSide);
        this.login = postgresql().logins().forward(client, this.database.connectionOf(role), role, protocolSession);
    }

    private String clientAnswer() {
        return this.clientSide.toString(StandardCharsets.UTF_8);
    }

    private static WireProtocolServer postgresql() {
        return ServiceLoader.load(WireProtocolServer.class).stream().map(ServiceLoader.Provider::get)
                .filter(plugin -> "postgresql".equals(plugin.name())).findFirst().orElseThrow();
    }
}
