package io.github.skyglass.ddc.gateway.intake.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import io.github.skyglass.ddc.database.spi.DatabaseProvider;
import io.github.skyglass.ddc.database.spi.GatewayAnswer;
import io.github.skyglass.ddc.database.spi.LoginCredentials;
import io.github.skyglass.ddc.database.spi.ProviderEndpoint;
import io.github.skyglass.ddc.database.spi.ProviderException;
import io.github.skyglass.ddc.database.spi.ProviderSession;
import io.github.skyglass.ddc.database.spi.SessionLease;
import io.github.skyglass.ddc.database.spi.TokenAdmission;
import io.github.skyglass.ddc.database.spi.PasswordAdmission;
import io.github.skyglass.ddc.database.spi.TokenLogins;
import io.github.skyglass.ddc.gateway.Secret;
import io.github.skyglass.ddc.gateway.access.RecordingLog;
import io.github.skyglass.ddc.gateway.intake.application.port.DatabaseProviderLoader;
import io.github.skyglass.ddc.gateway.intake.application.port.ProviderEndpoints;
import io.github.skyglass.ddc.gateway.intake.application.port.ReferenceDatabases;
import io.github.skyglass.ddc.gateway.intake.domain.NeutralProtocolAdmission;
import io.github.skyglass.ddc.gateway.intake.domain.ReferenceDatabase;
import io.github.skyglass.ddc.identity.spi.AccessToken;

/** The login of a WebSocket session: its version, reference, provider, credentials, and lease. */
class NeutralProtocolSessionServerUseCaseTest {
    private static final ReferenceDatabase BANK = new ReferenceDatabase("rewind-bank", "db", 5432, "bank",
            "postgresql");
    private static final NeutralLogin.ClientDetails CLIENT = new NeutralLogin.ClientDetails("teller-desk", "1.2",
            "ddc-test");

    private final ReferenceDatabases references = mock(ReferenceDatabases.class);
    private final DatabaseProviderLoader providers = mock(DatabaseProviderLoader.class);
    private final ProviderEndpoints endpoints = mock(ProviderEndpoints.class);
    private final TokenLogins tokenLogins = mock(TokenLogins.class);

    {
        when(this.tokenLogins.admitPasswordLogin(anyString())).thenReturn(PasswordAdmission.admitted());
    }
    private final DatabaseProvider provider = mock(DatabaseProvider.class);
    private final SessionLease lease = mock(SessionLease.class);
    private final List<String> log = new ArrayList<>();
    private final NeutralProtocolSessionServerUseCase server = new NeutralProtocolSessionServerUseCase(
            new NeutralProtocolAdmission(Set.of("https://teller.rewind-bank.example"), new TreeSet<>(Set.of(1))),
            this.references, "default", new NeutralProtocolSessionServerUseCase.Collaborators(this.providers,
                    this.endpoints, this.tokenLogins), new RecordingLog(this.log));

    NeutralProtocolSessionServerUseCaseTest() {
        when(this.lease.refusal()).thenReturn(Optional.empty());
        when(this.lease.end()).thenReturn(new CompletableFuture<>());
        when(this.references.find("rewind-bank")).thenReturn(Optional.of(BANK));
        when(this.providers.provider("postgresql")).thenReturn(Optional.of(this.provider));
        when(this.provider.name()).thenReturn("postgresql");
        final ProviderEndpoint endpoint = mock(ProviderEndpoint.class);
        when(this.endpoints.endpoint(BANK)).thenReturn(endpoint);
    }

    @Test
    void admitsHandshakesAndFirstMessagesByTheAdmissionsRules() {
        assertThat(this.server.handshake(Optional.empty())).isEmpty();
        assertThat(this.server.handshake(Optional.of("https://evil.example"))).isPresent();
        assertThat(this.server.firstMessage("login")).isEmpty();
        assertThat(this.server.firstMessage("execute")).isPresent();
    }

    @Test
    void opensAPasswordSessionAndLogsTheClient() throws ProviderException {
        final ProviderSession opened = mock(ProviderSession.class);
        when(this.provider.open(any(), any())).thenReturn(opened);
        final var outcome = this.server.logIn(login(new NeutralLogin.DatabasePassword("teller", Secret.of("pw"))), this.lease);
        assertThat(outcome).isInstanceOfSatisfying(NeutralProtocolSessionServerUseCase.LoginOutcome.LoggedIn.class,
                loggedIn -> assertThat(loggedIn.provider()).isEqualTo("postgresql"));
        final ArgumentCaptor<LoginCredentials> credentials = ArgumentCaptor.forClass(LoginCredentials.class);
        verify(this.provider).open(any(), credentials.capture());
        assertThat(credentials.getValue()).isInstanceOfSatisfying(LoginCredentials.Password.class, password ->
                assertThat(password.user()).isEqualTo("teller"));
        assertThat(this.log).singleElement().asString().contains("role teller").contains("rewind-bank")
                .contains("client teller-desk 1.2").contains("driver ddc-test");
        verify(this.lease, never()).close();
    }

    @Test
    void refusesAnUnknownVersionBeforeAnythingElseAndGivesTheLeaseBack() {
        final var outcome = this.server.logIn(new NeutralLogin(9, "rewind-bank",
                new NeutralLogin.DatabasePassword("teller", Secret.of("pw")), CLIENT), this.lease);
        assertThat(refusal(outcome).message()).startsWith("E-DDC-51:");
        verify(this.lease).close();
        verifyNoInteractions(this.providers);
    }

    @Test
    void refusesWhatTheLeaseRefuses() {
        when(this.lease.refusal()).thenReturn(Optional.of(new GatewayAnswer.Refused("53300", "E-DDC-41: full")));
        assertThat(refusal(this.server.logIn(login(new NeutralLogin.DatabasePassword("teller", Secret.of("pw"))), this.lease))
                .sqlState()).isEqualTo("53300");
        verify(this.lease).close();
    }

    @Test
    void usesTheDefaultReferenceForAnUnknownDatabaseAndRefusesWhenItIsMissing() throws ProviderException {
        when(this.references.find("default")).thenReturn(Optional.of(BANK));
        final ProviderSession opened = mock(ProviderSession.class);
        when(this.provider.open(any(), any())).thenReturn(opened);
        assertThat(this.server.logIn(new NeutralLogin(1, "other", new NeutralLogin.DatabasePassword("teller", Secret.of("pw")),
                CLIENT), this.lease)).isInstanceOf(NeutralProtocolSessionServerUseCase.LoginOutcome.LoggedIn.class);
        when(this.references.find("default")).thenReturn(Optional.empty());
        final var refused = refusal(this.server.logIn(new NeutralLogin(1, "other",
                new NeutralLogin.DatabasePassword("teller", Secret.of("pw")), CLIENT), this.lease));
        assertThat(refused.sqlState()).isEqualTo("3D000");
        assertThat(refused.message()).startsWith("E-DDC-56:").contains("ddc.gateway.references.default.url");
    }

    @Test
    void failsLoudlyWhenTheReferencesProviderIsNotInstalled() {
        when(this.providers.provider("postgresql")).thenReturn(Optional.empty());
        final NeutralLogin login = login(new NeutralLogin.DatabasePassword("teller", Secret.of("pw")));
        assertThatThrownBy(() -> this.server.logIn(login, this.lease)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not installed");
    }

    @Test
    void opensATokenSessionWithTheAdmittedToken() throws ProviderException {
        final CompletableFuture<String> tokenEnd = new CompletableFuture<>();
        when(this.tokenLogins.admitAccessToken("bank_app", "eyJ")).thenReturn(new TokenAdmission.Admitted(
                AccessToken.of("eyJ"), tokenEnd, () -> { }));
        final ProviderSession opened = mock(ProviderSession.class);
        when(this.provider.open(any(), any())).thenReturn(opened);
        final var outcome = this.server.logIn(login(new NeutralLogin.AccessToken("bank_app", Secret.of("eyJ"))), this.lease);
        final ArgumentCaptor<LoginCredentials> credentials = ArgumentCaptor.forClass(LoginCredentials.class);
        verify(this.provider).open(any(), credentials.capture());
        assertThat(credentials.getValue()).isInstanceOfSatisfying(LoginCredentials.Token.class, token ->
                assertThat(token.token().value()).isEqualTo("eyJ"));
        tokenEnd.complete("E-DDC-35: expired");
        assertThat(((NeutralProtocolSessionServerUseCase.LoginOutcome.LoggedIn) outcome).session().end())
                .isCompleted();
    }

    @Test
    void refusesARefusedTokenOrSecretWithInvalidAuthorization() {
        when(this.tokenLogins.admitClientSecret("bank-app", "s")).thenReturn(new TokenAdmission.Refused(
                "E-DDC-34: refused"));
        final var refused = refusal(this.server.logIn(login(new NeutralLogin.ClientSecret("bank-app", Secret.of("s"))),
                this.lease));
        assertThat(refused.sqlState()).isEqualTo("28000");
        assertThat(refused.message()).isEqualTo("E-DDC-34: refused");
        verify(this.lease).close();
    }

    @Test
    void reportsADatabaseRefusalToTheTokenAdmissionAndRefuses() throws ProviderException {
        final AtomicBoolean reported = new AtomicBoolean();
        when(this.tokenLogins.admitAccessToken("bank_app", "eyJ")).thenReturn(new TokenAdmission.Admitted(
                AccessToken.of("eyJ"), new CompletableFuture<>(), () -> reported.set(true)));
        when(this.provider.open(any(), any())).thenThrow(new ProviderException("28P01", "authentication failed",
                null));
        final var refused = refusal(this.server.logIn(login(new NeutralLogin.AccessToken("bank_app", Secret.of("eyJ"))),
                this.lease));
        assertThat(refused.sqlState()).isEqualTo("28000");
        assertThat(refused.message()).startsWith("E-DDC-57").contains("ddc-database", "pg_ident.conf");
        assertThat(reported).isTrue();
        verify(this.lease).close();
    }

    @Test
    void refusesARefusedPasswordWithWhatToCheckAndWithoutThePassword() throws ProviderException {
        when(this.provider.open(any(), any())).thenThrow(new ProviderException("28P01",
                "password authentication failed for user \"teller\"", null));
        final var refused = refusal(this.server.logIn(login(new NeutralLogin.DatabasePassword("teller",
                Secret.of("pw-wrong"))), this.lease));
        assertThat(refused.sqlState()).isEqualTo("28P01");
        assertThat(refused.message()).startsWith("E-DDC-58").contains("teller", "password").doesNotContain("pw-wrong");
        verify(this.lease).close();
    }

    @Test
    void passesOnAFailureOfTheDatabaseWithATokenThatIsNoRefusalOfTheToken() throws ProviderException {
        when(this.tokenLogins.admitAccessToken("bank_app", "eyJ")).thenReturn(new TokenAdmission.Admitted(
                AccessToken.of("eyJ"), new CompletableFuture<>(), () -> { }));
        when(this.provider.open(any(), any())).thenThrow(new ProviderException("53300", "too many connections",
                null));
        final var refused = refusal(this.server.logIn(login(new NeutralLogin.AccessToken("bank_app", Secret.of("eyJ"))),
                this.lease));
        assertThat(refused.sqlState()).isEqualTo("53300");
        assertThat(refused.message()).isEqualTo("too many connections");
    }

    @Test
    void namesTheClientsApplicationInTheDatabaseSessionOrClosesItWhenRefused() throws ProviderException {
        final ProviderSession named = mock(ProviderSession.class);
        when(this.provider.open(any(), any())).thenReturn(named);
        this.server.logIn(login(new NeutralLogin.DatabasePassword("teller", Secret.of("pw"))), this.lease);
        verify(named).setApplicationName("teller-desk");
        final ProviderSession unnamed = mock(ProviderSession.class);
        when(this.provider.open(any(), any())).thenReturn(unnamed);
        this.server.logIn(new NeutralLogin(1, "rewind-bank", new NeutralLogin.DatabasePassword("teller",
                Secret.of("pw")), new NeutralLogin.ClientDetails(NeutralLogin.ClientDetails.UNKNOWN, "1", "x")),
                this.lease);
        verify(unnamed, never()).setApplicationName(any());
        final ProviderSession refusing = mock(ProviderSession.class);
        doThrow(new ProviderException("08006", "connection lost", null)).when(refusing)
                .setApplicationName("teller-desk");
        when(this.provider.open(any(), any())).thenReturn(refusing);
        assertThat(refusal(this.server.logIn(login(new NeutralLogin.DatabasePassword("teller", Secret.of("pw"))),
                this.lease)).sqlState()).isEqualTo("08006");
        verify(refusing).close();
    }

    private static NeutralLogin login(final NeutralLogin.Credentials credentials) {
        return new NeutralLogin(1, "rewind-bank", credentials, CLIENT);
    }

    private static io.github.skyglass.ddc.gateway.intake.domain.Refusal refusal(
            final NeutralProtocolSessionServerUseCase.LoginOutcome outcome) {
        assertThat(outcome).isInstanceOf(NeutralProtocolSessionServerUseCase.LoginOutcome.Refused.class);
        return ((NeutralProtocolSessionServerUseCase.LoginOutcome.Refused) outcome).refusal();
    }
}
