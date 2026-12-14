package io.github.skyglass.ddc.gateway.access.application.service;

import java.lang.System.Logger.Level;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import io.github.skyglass.ddc.database.spi.TokenAdmission;
import io.github.skyglass.ddc.ddd.ApplicationService;
import io.github.skyglass.ddc.errors.ErrorMessage;
import io.github.skyglass.ddc.gateway.access.application.port.LoginTimer;
import io.github.skyglass.ddc.gateway.access.domain.ClientAdmission;
import io.github.skyglass.ddc.gateway.access.domain.PasswordLogins;
import io.github.skyglass.ddc.gateway.access.domain.TokenLogin;
import io.github.skyglass.ddc.identity.spi.AccessToken;
import io.github.skyglass.ddc.identity.spi.ClientCredentials;
import io.github.skyglass.ddc.identity.spi.IssuedToken;
import io.github.skyglass.ddc.identity.spi.RefreshToken;
import io.github.skyglass.ddc.identity.spi.RefreshedToken;
import io.github.skyglass.ddc.identity.spi.TokenRefusedException;
import io.github.skyglass.ddc.identity.spi.TokenValidator;
import io.github.skyglass.ddc.identity.spi.ValidatedToken;

/**
 * Admits a password login of a role that the database lets log in only with a token
 * ({@code uc~access.token-login-admitter~1}): the password is the client's access token, which the identity provider
 * checks before the gateway forwards it, or, with {@code ddc.gateway.protocol.password-logins=client-secret}, the
 * client's secret, which the gateway exchanges for the client's token, with the client ID as the role. The database
 * authenticates the token and maps its subject to the role (ADR-58, ADR-61). A forwarded token's session ends at its
 * expiry; a client-secret session goes on while the gateway renews its token.
 */
@ApplicationService
@Service
public class TokenLoginAdmitterUseCase {
    private final TokenValidator validator;
    private final ClientCredentials credentials;
    private final PasswordLogins passwordLogins;
    private final LoginTimer timer;
    private final System.Logger log;
    private final ClientAdmission admission;

    @Autowired
    TokenLoginAdmitterUseCase(final TokenValidator validator, final ClientCredentials credentials,
            @Value("${ddc.gateway.protocol.password-logins:postgresql}") final String passwordLogins,
            final LoginTimer timer, @Value("${ddc.gateway.protocol.admission:role}") final String admission) {
        this(validator, credentials, PasswordLogins.of(passwordLogins), timer,
                System.getLogger(TokenLoginAdmitterUseCase.class.getName()), ClientAdmission.of(admission));
    }

    /**
     * @param validator      checks a client's access token
     * @param credentials    issues a client's token for its secret
     * @param passwordLogins what a password means
     * @param timer          the time now, and the work at a token's expiry or renewal
     */
    public TokenLoginAdmitterUseCase(final TokenValidator validator, final ClientCredentials credentials,
            final PasswordLogins passwordLogins, final LoginTimer timer) {
        this(validator, credentials, passwordLogins, timer,
                System.getLogger(TokenLoginAdmitterUseCase.class.getName()));
    }

    /**
     * @param validator      checks a client's access token
     * @param credentials    issues a client's token for its secret
     * @param passwordLogins what a password means
     * @param timer          the time now, and the work at a token's expiry or renewal
     * @param log            the operator's log, which names a refused token's subject for the DBA
     */
    public TokenLoginAdmitterUseCase(final TokenValidator validator, final ClientCredentials credentials,
            final PasswordLogins passwordLogins, final LoginTimer timer, final System.Logger log) {
        this(validator, credentials, passwordLogins, timer, log, ClientAdmission.NONE);
    }

    /**
     * @param validator      the identity provider's check of a token
     * @param credentials    the identity provider's exchange of a client's secret for its token
     * @param passwordLogins what a password means
     * @param timer          when a token expires or is renewed
     * @param log            where refusals are explained for the operator
     * @param admission      which clients the identity provider admits (ADR-145)
     */
    public TokenLoginAdmitterUseCase(final TokenValidator validator, final ClientCredentials credentials,
            final PasswordLogins passwordLogins, final LoginTimer timer, final System.Logger log,
            final ClientAdmission admission) {
        this.admission = admission;
        this.log = log;
        this.validator = validator;
        this.credentials = credentials;
        this.passwordLogins = passwordLogins;
        this.timer = timer;
        if (passwordLogins == PasswordLogins.CLIENT_SECRET) {
            warnOfClientSecrets(log);
        }
    }

    /** Tells the operator at the start that clients' reusable secrets pass through the gateway (ADR-182). */
    // [impl -> dsn~database-certificate-at-the-gateway~1]
    private static void warnOfClientSecrets(final System.Logger log) {
        log.log(Level.WARNING, ErrorMessage.warning("W-DDC-46")
                .message("ddc.gateway.protocol.password-logins is client-secret, so clients' reusable secrets pass "
                        + "through this instance; a compromised instance could log in as those clients from anywhere.")
                .mitigation("Let clients log in with their own access tokens and set "
                        + "ddc.gateway.protocol.password-logins to postgresql, or rotate the secrets after any suspected "
                        + "compromise.")
                .toString());
    }

    /**
     * @param role     the role the client logs in as, which its startup message names
     * @param password the client's access token, or its client secret
     * @return the token to send to the database and when its session ends, or why the gateway refuses the login
     */
    // [impl -> dsn~pluggable-openid-provider~1]
    public TokenAdmission admit(final String role, final String password) {
        return switch (this.passwordLogins) {
            case POSTGRESQL -> admitAccessToken(role, password);
            case CLIENT_SECRET -> admitClientSecret(role, password);
        };
    }

    /**
     * @param role  the role the client logs in as
     * @param token the client's access token
     * @return the token to send to the database and when its session ends, or why the gateway refuses the login
     */
    // [impl -> dsn~pluggable-openid-provider~1]
    public TokenAdmission admitAccessToken(final String role, final String token) {
        switch (this.validator.kind(token)) {
            case REFRESH_TOKEN -> {
                return admitRefreshToken(role, RefreshToken.of(token));
            }
            case BOUND_REFRESH_TOKEN -> {
                return refusedBoundRefreshToken(role);
            }
            case ACCESS_TOKEN -> {
                // checked below
            }
        }
        try {
            final ValidatedToken validated = this.validator.validate(token);
            if (!admitted(validated.roles())) {
                return refused(role, "access token", new TokenRefusedException("its subject " + validated.subject()
                        + " lacks " + ClientAdmission.CLIENT_ROLE));
            }
            return forwarded(role, token, validated);
        } catch (final TokenRefusedException exception) {
            return refused(role, "access token", exception);
        }
    }

    /**
     * @param clientId the client's ID, which is also the role it logs in as
     * @param secret   the client's secret, which the gateway exchanges for the client's token
     * @return the token to send to the database and when its session ends, or why the gateway refuses the login
     */
    public TokenAdmission admitClientSecret(final String clientId, final String secret) {
        try {
            final IssuedToken issued = this.credentials.tokenFor(clientId, secret);
            if (!admitted(issued.roles())) {
                return refusedSecret(clientId, "its account lacks " + ClientAdmission.CLIENT_ROLE);
            }
            return exchanged(clientId, secret, issued);
        } catch (final TokenRefusedException exception) {
            return refusedSecret(clientId, exception.getMessage());
        }
    }

    /**
     * A wrong secret, an unknown client, a disabled client, and a client without the role get the same answer, that of
     * a wrong password, so that no answer tells which clients exist; the reason goes only to the operator's log.
     */
    // [impl -> dsn~postgresql-authorizes-keycloak-admits~1]
    private TokenAdmission refusedSecret(final String clientId, final String reason) {
        this.log.log(Level.INFO, "The gateway refused the client-secret login of client {0}: {1}", clientId, reason);
        return new TokenAdmission.Refused(ErrorMessage.error("E-DDC-81")
                .message("password authentication failed for user {{client}}", clientId)
                .mitigation("Check the client ID and its secret, and ask the administrator whether the client may log "
                        + "in through the gateway.")
                .toString(), TokenAdmission.Refused.INVALID_PASSWORD);
    }

    /**
     * Exchanges a person's refresh token for her own access token, and renews it with the newest refresh token.
     *
     * @param role         the role the person logs in as
     * @param refreshToken her refresh token
     * @return her access token and when the session ends, or the answer of a wrong password
     */
    // [impl -> dsn~identity-provider-classifies-a-token~1]
    private TokenAdmission admitRefreshToken(final String role, final RefreshToken refreshToken) {
        try {
            final RefreshedToken refreshed = this.credentials.refresh(refreshToken);
            if (!admitted(refreshed.issued().roles())) {
                return refusedRefreshToken(role, "its account lacks " + ClientAdmission.CLIENT_ROLE);
            }
            final AtomicReference<RefreshToken> newest = new AtomicReference<>(refreshed.refreshToken());
            return renewed(role, refreshed.issued(), () -> {
                final RefreshedToken next = this.credentials.refresh(newest.get());
                newest.set(next.refreshToken());
                return next.issued();
            }, Renewal.REFRESH_TOKEN);
        } catch (final TokenRefusedException exception) {
            return refusedRefreshToken(role, exception.getMessage());
        }
    }

    /** A refused refresh token answers like a wrong password, whatever the reason, which only the log names. */
    // [impl -> dsn~postgresql-authorizes-keycloak-admits~1]
    private TokenAdmission refusedRefreshToken(final String role, final String reason) {
        this.log.log(Level.INFO, "The gateway refused the refresh-token login of role {0}: {1}", role, reason);
        return new TokenAdmission.Refused(ErrorMessage.error("E-DDC-82")
                .message("password authentication failed for user {{role}}", role)
                .mitigation("Log in with a new refresh token of the configured realm, requested with the scope "
                        + "ddc-database, and ask the administrator whether your account may log in through the "
                        + "gateway.")
                .toString(), TokenAdmission.Refused.INVALID_PASSWORD);
    }

    private TokenAdmission refusedBoundRefreshToken(final String role) {
        this.log.log(Level.INFO, "The gateway refused the DPoP-bound refresh token of role {0}", role);
        return new TokenAdmission.Refused(ErrorMessage.error("E-DDC-84")
                .message("The refresh token given as the password of role {{role}} is bound with DPoP to the key of "
                        + "the tool that requested it, so the gateway cannot renew it.", role)
                .mitigation("Request the refresh token from a client of the realm that does not bind tokens with "
                        + "DPoP, such as ddc-console, or log in with an access token.")
                .toString());
    }

    /** Whether the identity provider admits the token's subject; a token is only issued to an enabled account. */
    // [impl -> dsn~postgresql-authorizes-keycloak-admits~1]
    private boolean admitted(final Set<String> roles) {
        return this.admission.admits(true, roles);
    }

    private TokenAdmission refused(final String role, final String kind, final TokenRefusedException exception) {
        this.log.log(Level.INFO, "The gateway refused the token login of role {0}: {1}", role, exception.getMessage());
        return new TokenAdmission.Refused(ErrorMessage.error("E-DDC-34")
                .message("The gateway refused the {{kind}} given as the password of role {{role}}.", kind, role)
                .mitigation("Log in with a fresh access token of the configured realm that carries the scope "
                        + "ddc-database and has not expired, and ask the DBA to map its subject to the role.")
                .toString());
    }

    // [impl -> dsn~gateway-ends-token-sessions~1]
    private TokenAdmission forwarded(final String role, final String token, final ValidatedToken validated) {
        final TokenLogin login = new TokenLogin(validated.subject(), role, validated.expiry(), false);
        final CompletableFuture<String> sessionEnd = new CompletableFuture<>();
        final Runnable cancel = this.timer.at(login.expiry(), () -> sessionEnd.complete(ErrorMessage.error("E-DDC-35")
                .message("The access token of role {{role}} expired, so the gateway ended the session.", role)
                .mitigation("Keep a connection pool's maximum connection lifetime below the token's lifetime, or log "
                        + "in with a client secret, whose token the gateway renews.")
                .toString()));
        sessionEnd.whenComplete((message, ended) -> cancel.run());
        return new TokenAdmission.Admitted(AccessToken.of(token), sessionEnd, () -> refusedByDatabase(login));
    }

    private TokenAdmission exchanged(final String role, final String secret, final IssuedToken issued) {
        return renewed(role, issued, () -> this.credentials.tokenFor(role, secret), Renewal.CLIENT_SECRET);
    }

    private TokenAdmission renewed(final String role, final IssuedToken issued, final Renewer renewer,
            final Renewal renewal) {
        final TokenLogin login = new TokenLogin(issued.subject(), role, issued.expiry(), true);
        final CompletableFuture<String> sessionEnd = new CompletableFuture<>();
        final AtomicReference<Runnable> cancel = new AtomicReference<>();
        renewBefore(login, renewer, renewal, sessionEnd, cancel);
        sessionEnd.whenComplete((message, ended) -> cancel.get().run());
        return new TokenAdmission.Admitted(issued.token(), sessionEnd, () -> refusedByDatabase(login));
    }

    // [impl -> dsn~gateway-ends-token-sessions~1]
    private void renewBefore(final TokenLogin login, final Renewer renewer, final Renewal renewal,
            final CompletableFuture<String> sessionEnd, final AtomicReference<Runnable> cancel) {
        cancel.set(this.timer.at(login.renewalAt(this.timer.now()), () -> {
            try {
                final IssuedToken renewed = renewer.renew();
                if (!admitted(renewed.roles())) {
                    sessionEnd.complete(ErrorMessage.error("E-DDC-80")
                            .message("The account of role {{role}} may no longer log in through the gateway, so the "
                                    + "gateway ended the session.", login.role())
                            .mitigation("Ask the administrator to enable the account and give it ddc-gateway-client, "
                                    + "then log in again.")
                            .toString());
                } else if (!sessionEnd.isDone()) {
                    renewBefore(new TokenLogin(renewed.subject(), login.role(), renewed.expiry(), true), renewer,
                            renewal, sessionEnd, cancel);
                }
            } catch (final TokenRefusedException exception) {
                sessionEnd.complete(renewal.refused(this.log, login.role(), exception.getMessage()));
            }
        }));
    }

    /** Gets a renewable session its next access token. */
    @FunctionalInterface
    private interface Renewer {
        IssuedToken renew() throws TokenRefusedException;
    }

    /** What renews a session's token, and what the operator and the client learn when the provider refuses it. */
    private enum Renewal {
        CLIENT_SECRET {
            @Override
            String refused(final System.Logger log, final String role, final String reason) {
                log.log(Level.WARNING, ErrorMessage.warning("W-DDC-40")
                        .message("The identity provider refused to renew the token of client {{client}}: {{reason}}",
                                role, reason)
                        .mitigation("Check that the client is enabled in the identity provider and that its secret "
                                + "is current.")
                        .toString());
                return ErrorMessage.error("E-DDC-36")
                        .message("The identity provider refused to renew the token of client {{client}}, so the gateway "
                                + "ended the session.", role)
                        .mitigation("Check that the client is enabled in the identity provider and that its secret "
                                + "is current, then log in again.")
                        .toString();
            }
        },
        REFRESH_TOKEN {
            @Override
            String refused(final System.Logger log, final String role, final String reason) {
                log.log(Level.INFO, "The identity provider refused to renew the token of role {0}: {1}", role, reason);
                return ErrorMessage.error("E-DDC-83")
                        .message("The identity provider refused the refresh token of role {{role}}, so the gateway "
                                + "ended the session.", role)
                        .mitigation("The refresh token expired, was revoked, or its session at the identity provider "
                                + "ended: log in again with a new refresh token.")
                        .toString();
            }
        };

        abstract String refused(System.Logger log, String role, String reason);
    }

    private void refusedByDatabase(final TokenLogin login) {
        this.log.log(Level.WARNING, ErrorMessage.warning("W-DDC-37")
                .message("PostgreSQL refused the token of subject {{subject}} for role {{role}}.", login.subject(),
                        login.role())
                .mitigation("Map the subject to the role in pg_ident.conf, and check that the token carries the scope "
                        + "ddc-database.")
                .toString());
    }
}
