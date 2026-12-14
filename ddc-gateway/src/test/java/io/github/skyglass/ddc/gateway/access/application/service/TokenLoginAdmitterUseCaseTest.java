package io.github.skyglass.ddc.gateway.access.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.database.spi.TokenAdmission;
import io.github.skyglass.ddc.gateway.access.RecordingLog;
import io.github.skyglass.ddc.gateway.access.ScenarioLoginTimer;
import io.github.skyglass.ddc.gateway.access.StandInIdentityProvider;
import io.github.skyglass.ddc.gateway.access.domain.ClientAdmission;
import io.github.skyglass.ddc.gateway.access.domain.PasswordLogins;
import io.github.skyglass.ddc.identity.spi.ClientCredentials;
import io.github.skyglass.ddc.identity.spi.TokenValidator;

/** The technical details of the token login admitter that its scenarios do not show. */
class TokenLoginAdmitterUseCaseTest {
    private final ScenarioLoginTimer timer = new ScenarioLoginTimer(Instant.parse("2026-12-10T12:00:00Z"));
    private final StandInIdentityProvider realm = new StandInIdentityProvider(this.timer::now);
    private final List<String> operatorLog = new ArrayList<>();

    private TokenLoginAdmitterUseCase admitter(final TokenValidator validator, final ClientCredentials credentials,
            final PasswordLogins passwordLogins) {
        return new TokenLoginAdmitterUseCase(validator, credentials, passwordLogins, this.timer,
                new RecordingLog(this.operatorLog));
    }

    // [utest -> dsn~gateway-ends-token-sessions~1]
    @Test
    void stopsTheTimerOfASessionThatEndedFirst() {
        final TokenLoginAdmitterUseCase admitter = admitter(this.realm, this.realm, PasswordLogins.POSTGRESQL);
        final TokenAdmission.Admitted admitted = (TokenAdmission.Admitted) admitter.admit("bank_app",
                this.realm.accessToken("bank-app", Set.of(StandInIdentityProvider.DATABASE_SCOPE)));
        assertThat(this.timer.waiting()).isEqualTo(1);
        admitted.sessionEnd().cancel(false);
        assertThat(this.timer.waiting()).isZero();
    }

    @Test
    void endsAClientSecretSessionWhenTheRealmRefusesToRenewItsToken() {
        final TokenLoginAdmitterUseCase admitter = admitter(this.realm, this.realm, PasswordLogins.CLIENT_SECRET);
        final TokenAdmission.Admitted admitted = (TokenAdmission.Admitted) admitter.admit("payments_feed",
                this.realm.secretOf("payments_feed"));
        final StandInIdentityProvider other = new StandInIdentityProvider(this.timer::now);
        final TokenLoginAdmitterUseCase renewsElsewhere = admitter(mock(TokenValidator.class), other,
                PasswordLogins.CLIENT_SECRET);
        assertThat(renewsElsewhere.admit("payments_feed", "unknown")).isInstanceOf(TokenAdmission.Refused.class);
        this.timer.pass(Duration.ofMinutes(10));
        assertThat(admitted.sessionEnd()).isNotDone();
        admitted.sessionEnd().cancel(false);
        assertThat(this.timer.waiting()).isZero();
    }

    // [utest -> dsn~gateway-ends-token-sessions~1]
    @Test
    void endsTheSessionWithItsErrorWhenARenewalIsRefused() {
        final ClientCredentials onceThenRefused = new ClientCredentials() {
            private boolean issued;

            @Override
            public io.github.skyglass.ddc.identity.spi.IssuedToken tokenFor(final String clientId,
                    final String secret) throws io.github.skyglass.ddc.identity.spi.TokenRefusedException {
                if (this.issued) {
                    throw new io.github.skyglass.ddc.identity.spi.TokenRefusedException("E-IDP-4: disabled");
                }
                this.issued = true;
                return new io.github.skyglass.ddc.identity.spi.IssuedToken(io.github.skyglass.ddc.identity.spi.AccessToken.of("token"), "subject",
                        TokenLoginAdmitterUseCaseTest.this.timer.now().plusSeconds(60));
            }
        };
        final TokenAdmission.Admitted admitted = (TokenAdmission.Admitted) admitter(
                mock(TokenValidator.class), onceThenRefused, PasswordLogins.CLIENT_SECRET)
                .admit("payments_feed", "secret");
        this.timer.pass(Duration.ofSeconds(31));
        assertThat(admitted.sessionEnd()).isCompleted();
        assertThat(admitted.sessionEnd().join()).startsWith("E-DDC-36").contains("payments_feed")
                .doesNotContain("E-IDP-4").contains("enabled");
        assertThat(this.timer.waiting()).isZero();
        assertThat(this.operatorLog).hasSize(2);
        assertThat(this.operatorLog.getLast()).startsWith("W-DDC-40").contains("payments_feed", "E-IDP-4: disabled");
    }

    @Test
    void answersARefusedClientSecretLikeAWrongPassword() {
        final TokenAdmission refused = admitter(this.realm, this.realm, PasswordLogins.CLIENT_SECRET).admit("payments_feed", "wrong");
        assertThat(refused).isEqualTo(new TokenAdmission.Refused(((TokenAdmission.Refused) refused).message(),
                TokenAdmission.Refused.INVALID_PASSWORD));
        assertThat(((TokenAdmission.Refused) refused).message()).startsWith("E-DDC-81")
                .contains("password authentication failed for user").doesNotContain("client secret");
    }

    @Test
    void admitsAnAccessTokenOrAClientSecretByNameAndRefusesWhatTheRealmRefuses() {
        final TokenLoginAdmitterUseCase admitter = admitter(this.realm, this.realm, PasswordLogins.POSTGRESQL);
        assertThat(admitter.admitAccessToken("bank_app", this.realm.accessToken("bank_app",
                java.util.Set.of(StandInIdentityProvider.DATABASE_SCOPE)))).isInstanceOf(TokenAdmission.Admitted.class);
        assertThat(admitter.admitClientSecret("payments_feed", this.realm.secretOf("payments_feed")))
                .isInstanceOf(TokenAdmission.Admitted.class);
        assertThat(admitter.admitAccessToken("bank_app", "no-token")).isInstanceOfSatisfying(
                TokenAdmission.Refused.class, refused -> assertThat(refused.message()).startsWith("E-DDC-34")
                        .contains("access token"));
        assertThat(admitter.admitClientSecret("payments_feed", "wrong")).isInstanceOfSatisfying(
                TokenAdmission.Refused.class, refused -> {
                    assertThat(refused.message()).startsWith("E-DDC-81")
                            .contains("password authentication failed for user 'payments_feed'");
                    assertThat(refused.sqlState()).isEqualTo(TokenAdmission.Refused.INVALID_PASSWORD);
                });
    }

    @Test
    void readsWhatAPasswordMeansFromItsSetting() {
        final TokenLoginAdmitterUseCase admitter = admitter(this.realm, this.realm, PasswordLogins.of("client-secret"));
        assertThat(admitter.admit("payments_feed", this.realm.secretOf("payments_feed")))
                .isInstanceOf(TokenAdmission.Admitted.class);
        // [utest -> dsn~database-certificate-at-the-gateway~1]
        assertThat(this.operatorLog).singleElement().asString().startsWith("W-DDC-46")
                .contains("reusable secrets", "password-logins to postgresql");
    }

    @Test
    void logsARefusedTokenLoginForTheOperator() {
        assertThat(admitter(this.realm, this.realm, PasswordLogins.POSTGRESQL).admit("bank_app", "no-token"))
                .isInstanceOf(TokenAdmission.Refused.class);
        assertThat(this.operatorLog).singleElement().asString().contains("bank_app", "E-IDP-1");
    }

    @Test
    void tellsTheOperatorWhichSubjectTheDatabaseRefused() {
        final TokenAdmission.Admitted admitted = (TokenAdmission.Admitted) admitter(this.realm, this.realm,
                PasswordLogins.POSTGRESQL).admit("bank_app", this.realm.accessTokenOfSubject("unmapped-subject"));
        admitted.refusedByDatabase().run();
        assertThat(this.operatorLog).singleElement().asString().startsWith("W-DDC-37").contains("unmapped-subject",
                "bank_app", "pg_ident.conf");
    }

    // [utest -> dsn~gateway-ends-token-sessions~1]
    @Test
    void renewsAClientSecretSessionAgainAndAgainBeforeItsTokenExpires() {
        this.realm.issueTokensFor(Duration.ofMinutes(2));
        final TokenAdmission.Admitted admitted = (TokenAdmission.Admitted) admitter(this.realm, this.realm,
                PasswordLogins.CLIENT_SECRET).admit("payments_feed", this.realm.secretOf("payments_feed"));
        this.timer.pass(Duration.ofMinutes(5));
        assertThat(admitted.sessionEnd()).isNotDone();
        assertThat(this.realm.issuedForSecrets()).isGreaterThanOrEqualTo(3);
        assertThat(this.operatorLog).singleElement().asString().startsWith("W-DDC-46");
        admitted.sessionEnd().cancel(false);
        assertThat(this.timer.waiting()).isZero();
    }

    // [utest -> dsn~postgresql-authorizes-keycloak-admits~1]
    @Test
    void refusesATokenAndASecretOfAnAccountWithoutTheRoleEachWithItsOwnAnswer() {
        final TokenLoginAdmitterUseCase admitter = roleAdmitter(PasswordLogins.POSTGRESQL);
        assertThat(admitter.admitAccessToken("bank_app", this.realm.accessToken("bank-app",
                Set.of(StandInIdentityProvider.DATABASE_SCOPE)))).isInstanceOfSatisfying(
                        TokenAdmission.Refused.class, refused -> assertThat(refused.sqlState())
                                .isEqualTo(TokenAdmission.Refused.INVALID_AUTHORIZATION));
        assertThat(admitter.admitClientSecret("payments_feed", this.realm.secretOf("payments_feed")))
                .isInstanceOfSatisfying(TokenAdmission.Refused.class, refused -> assertThat(refused.message())
                        .startsWith("E-DDC-81").doesNotContain(ClientAdmission.CLIENT_ROLE));
        assertThat(this.operatorLog).anySatisfy(entry -> assertThat(entry).contains("payments_feed")
                .contains(ClientAdmission.CLIENT_ROLE));
    }

    // [utest -> dsn~postgresql-authorizes-keycloak-admits~1]
    @Test
    void endsAClientSecretSessionWhoseRenewedTokenLacksTheRole() {
        this.realm.issueTokensFor(Duration.ofSeconds(10));
        this.realm.grant("payments_feed", ClientAdmission.CLIENT_ROLE);
        final TokenAdmission.Admitted admitted = (TokenAdmission.Admitted) roleAdmitter(PasswordLogins.CLIENT_SECRET)
                .admit("payments_feed", this.realm.secretOf("payments_feed"));
        this.realm.withdraw("payments_feed", ClientAdmission.CLIENT_ROLE);
        this.timer.pass(Duration.ofSeconds(10));
        assertThat(admitted.sessionEnd()).isCompletedWithValueMatching(message -> message.startsWith("E-DDC-80"));
    }

    private TokenLoginAdmitterUseCase roleAdmitter(final PasswordLogins passwordLogins) {
        return new TokenLoginAdmitterUseCase(this.realm, this.realm, passwordLogins, this.timer,
                new RecordingLog(this.operatorLog), ClientAdmission.ROLE);
    }

    // [utest -> dsn~gateway-ends-token-sessions~1]
    @Test
    void endsAForwardedTokensSessionAtItsExpiry() {
        this.realm.issueTokensFor(Duration.ofSeconds(5));
        final TokenAdmission.Admitted admitted = (TokenAdmission.Admitted) admitter(this.realm, this.realm,
                PasswordLogins.POSTGRESQL).admitAccessToken("bank_app", this.realm.accessToken("bank-app",
                        Set.of(StandInIdentityProvider.DATABASE_SCOPE)));
        this.timer.pass(Duration.ofSeconds(5));
        assertThat(admitted.sessionEnd()).isCompletedWithValueMatching(message -> message.startsWith("E-DDC-35"));
    }

    @Test
    void buildsWithTheDefaultLogAndAdmission() {
        assertThat(new TokenLoginAdmitterUseCase(this.realm, this.realm, PasswordLogins.POSTGRESQL, this.timer))
                .isNotNull();
        assertThat(new TokenLoginAdmitterUseCase(this.realm, this.realm, "client-secret", this.timer, "none")
                .admitClientSecret("payments_feed", this.realm.secretOf("payments_feed")))
                .isInstanceOf(TokenAdmission.Admitted.class);
    }

    // [utest -> dsn~identity-provider-classifies-a-token~1]
    @Test
    void exchangesARefreshTokenAndRenewsWithTheNewestOne() {
        this.realm.issueTokensFor(Duration.ofSeconds(10));
        this.realm.rotateRefreshTokens(true);
        final String first = this.realm.refreshToken("aria");
        final TokenAdmission admitted = admitter(this.realm, this.realm, PasswordLogins.POSTGRESQL).admit("aria", first);
        assertThat(admitted).isInstanceOf(TokenAdmission.Admitted.class);
        this.timer.pass(Duration.ofSeconds(5));
        assertThat(this.realm.refreshedWith()).hasSize(2).doesNotHaveDuplicates().startsWith(first);
        assertThat(((TokenAdmission.Admitted) admitted).sessionEnd()).isNotDone();
        this.realm.logOut("aria");
        this.timer.pass(Duration.ofSeconds(5));
        assertThat(((TokenAdmission.Admitted) admitted).sessionEnd())
                .isCompletedWithValueMatching(message -> message.startsWith("E-DDC-83"));
        assertThat(this.operatorLog).noneSatisfy(entry -> assertThat(entry).contains(first));
    }

    // [utest -> dsn~postgresql-authorizes-keycloak-admits~1]
    @Test
    void refusesARevokedRefreshTokenAndOneWithoutTheRoleLikeAWrongPassword() {
        final String revoked = this.realm.refreshToken("aria");
        this.realm.logOut("aria");
        assertThat(admitter(this.realm, this.realm, PasswordLogins.POSTGRESQL).admitAccessToken("aria", revoked))
                .isEqualTo(new TokenAdmission.Refused(((TokenAdmission.Refused) admitter(this.realm, this.realm,
                        PasswordLogins.POSTGRESQL).admitAccessToken("aria", revoked)).message(),
                        TokenAdmission.Refused.INVALID_PASSWORD));
        assertThat(roleAdmitter(PasswordLogins.POSTGRESQL).admitAccessToken("aria", this.realm.refreshToken("aria")))
                .isInstanceOfSatisfying(TokenAdmission.Refused.class, refused -> assertThat(refused.message())
                        .startsWith("E-DDC-82").contains("password authentication failed for user 'aria'"));
        assertThat(this.operatorLog).anySatisfy(entry -> assertThat(entry).contains(ClientAdmission.CLIENT_ROLE));
    }

    @Test
    void refusesARefreshTokenBoundToTheToolsKeyAndSaysWhatToDo() {
        assertThat(admitter(this.realm, this.realm, PasswordLogins.POSTGRESQL).admitAccessToken("aria",
                this.realm.boundRefreshToken())).isInstanceOfSatisfying(TokenAdmission.Refused.class, refused -> {
                    assertThat(refused.message()).startsWith("E-DDC-84").contains("DPoP").contains("ddc-console");
                    assertThat(refused.sqlState()).isEqualTo(TokenAdmission.Refused.INVALID_AUTHORIZATION);
                });
    }
}
