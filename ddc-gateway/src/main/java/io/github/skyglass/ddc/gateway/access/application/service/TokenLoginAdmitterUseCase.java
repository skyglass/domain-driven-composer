package io.github.skyglass.ddc.gateway.access.application.service;

import java.lang.System.Logger.Level;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import io.github.skyglass.ddc.database.spi.TokenAdmission;
import io.github.skyglass.ddc.ddd.ApplicationService;
import io.github.skyglass.ddc.errors.ErrorMessage;
import io.github.skyglass.ddc.gateway.access.application.port.LoginTimer;
import io.github.skyglass.ddc.gateway.access.domain.PasswordLogins;
import io.github.skyglass.ddc.gateway.access.domain.TokenLogin;
import io.github.skyglass.ddc.identity.spi.AccessToken;
import io.github.skyglass.ddc.identity.spi.ClientCredentials;
import io.github.skyglass.ddc.identity.spi.IssuedToken;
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

    @Autowired
    TokenLoginAdmitterUseCase(final TokenValidator validator, final ClientCredentials credentials,
            @Value("${ddc.gateway.protocol.password-logins:postgresql}") final String passwordLogins,
            final LoginTimer timer) {
        this(validator, credentials, PasswordLogins.of(passwordLogins), timer);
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
        log.log(Level.WARNING, ErrorMessage.warning("W-GW-46")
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
        try {
            return forwarded(role, token, this.validator.validate(token));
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
            return exchanged(clientId, secret, this.credentials.tokenFor(clientId, secret));
        } catch (final TokenRefusedException exception) {
            return refused(clientId, "client secret", exception);
        }
    }

    private TokenAdmission refused(final String role, final String kind, final TokenRefusedException exception) {
        this.log.log(Level.INFO, "The gateway refused the token login of role {0}: {1}", role, exception.getMessage());
        return new TokenAdmission.Refused(ErrorMessage.error("E-GW-34")
                .message("The gateway refused the {{kind}} given as the password of role {{role}}.", kind, role)
                .mitigation("Log in with a fresh access token of the configured realm that carries the scope "
                        + "ddc-database and has not expired, and ask the DBA to map its subject to the role.")
                .toString());
    }

    // [impl -> dsn~gateway-ends-token-sessions~1]
    private TokenAdmission forwarded(final String role, final String token, final ValidatedToken validated) {
        final TokenLogin login = new TokenLogin(validated.subject(), role, validated.expiry(), false);
        final CompletableFuture<String> sessionEnd = new CompletableFuture<>();
        final Runnable cancel = this.timer.at(login.expiry(), () -> sessionEnd.complete(ErrorMessage.error("E-GW-35")
                .message("The access token of role {{role}} expired, so the gateway ended the session.", role)
                .mitigation("Keep a connection pool's maximum connection lifetime below the token's lifetime, or log "
                        + "in with a client secret, whose token the gateway renews.")
                .toString()));
        sessionEnd.whenComplete((message, ended) -> cancel.run());
        return new TokenAdmission.Admitted(AccessToken.of(token), sessionEnd, () -> refusedByDatabase(login));
    }

    private TokenAdmission exchanged(final String role, final String secret, final IssuedToken issued) {
        final TokenLogin login = new TokenLogin(issued.subject(), role, issued.expiry(), true);
        final CompletableFuture<String> sessionEnd = new CompletableFuture<>();
        final AtomicReference<Runnable> cancel = new AtomicReference<>();
        renewBefore(login, secret, sessionEnd, cancel);
        sessionEnd.whenComplete((message, ended) -> cancel.get().run());
        return new TokenAdmission.Admitted(issued.token(), sessionEnd, () -> refusedByDatabase(login));
    }

    // [impl -> dsn~gateway-ends-token-sessions~1]
    private void renewBefore(final TokenLogin login, final String secret, final CompletableFuture<String> sessionEnd,
            final AtomicReference<Runnable> cancel) {
        cancel.set(this.timer.at(login.renewalAt(this.timer.now()), () -> {
            try {
                final IssuedToken renewed = this.credentials.tokenFor(login.role(), secret);
                if (!sessionEnd.isDone()) {
                    renewBefore(new TokenLogin(renewed.subject(), login.role(), renewed.expiry(), true), secret,
                            sessionEnd, cancel);
                }
            } catch (final TokenRefusedException exception) {
                this.log.log(Level.WARNING, ErrorMessage.warning("W-GW-40")
                        .message("The identity provider refused to renew the token of client {{client}}: {{reason}}",
                                login.role(), exception.getMessage())
                        .mitigation("Check that the client is enabled in the identity provider and that its secret "
                                + "is current.")
                        .toString());
                sessionEnd.complete(ErrorMessage.error("E-GW-36")
                        .message("The identity provider refused to renew the token of client {{client}}, so the gateway "
                                + "ended the session.", login.role())
                        .mitigation("Check that the client is enabled in the identity provider and that its secret "
                                + "is current, then log in again.")
                        .toString());
            }
        }));
    }

    private void refusedByDatabase(final TokenLogin login) {
        this.log.log(Level.WARNING, ErrorMessage.warning("W-GW-37")
                .message("PostgreSQL refused the token of subject {{subject}} for role {{role}}.", login.subject(),
                        login.role())
                .mitigation("Map the subject to the role in pg_ident.conf, and check that the token carries the scope "
                        + "ddc-database.")
                .toString());
    }
}
