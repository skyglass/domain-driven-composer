package io.github.skyglass.ddc.gateway.access.application.service;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import io.github.skyglass.ddc.database.spi.PasswordAdmission;
import io.github.skyglass.ddc.ddd.ApplicationService;
import io.github.skyglass.ddc.errors.ErrorMessage;
import io.github.skyglass.ddc.gateway.access.domain.ClientAdmission;
import io.github.skyglass.ddc.identity.spi.ClientAccount;
import io.github.skyglass.ddc.identity.spi.ClientAccounts;
import io.github.skyglass.ddc.identity.spi.IdentityProviderUnavailableException;

/**
 * Admits a password login that the gateway relays to the database unchanged, by the client's account at the identity
 * provider, and ends the open password sessions of this instance whose account was disabled or lost the gateway's
 * client role (ADR-145). The database's own password check and the role's grants decide everything else.
 */
@ApplicationService
public class ClientAuthorizerUseCase {
    private final ClientAccounts accounts;
    private final ClientAdmission admission;
    private final Logger log;
    private final Map<String, Set<CompletableFuture<String>>> sessions = new ConcurrentHashMap<>();

    /**
     * @param accounts  the identity provider's accounts
     * @param admission which clients are admitted
     * @param log       where refusals are explained for the operator
     */
    public ClientAuthorizerUseCase(final ClientAccounts accounts, final ClientAdmission admission,
            final Logger log) {
        this.accounts = accounts;
        this.admission = admission;
        this.log = log;
    }

    /** @return which clients are admitted */
    public ClientAdmission admission() {
        return this.admission;
    }

    /**
     * @param role the role the client logs in as, the name of its account
     * @return whether the login may go on, and the end of its session
     */
    // [impl -> dsn~postgresql-authorizes-keycloak-admits~1]
    public PasswordAdmission admitPasswordLogin(final String role) {
        if (this.admission == ClientAdmission.NONE) {
            return PasswordAdmission.admitted();
        }
        final Optional<ClientAccount> account;
        try {
            account = this.accounts.account(role);
        } catch (final IdentityProviderUnavailableException exception) {
            this.log.log(Level.WARNING, exception.getMessage());
            return new PasswordAdmission.Refused(ErrorMessage.error("E-DDC-75")
                    .message("The gateway cannot check the account of role {{role}} now, so it refuses the login.",
                            role)
                    .mitigation("Log in again later; the operator checks that the identity provider is reachable.")
                    .toString());
        }
        if (!admitted(account)) {
            this.log.log(Level.INFO, "The gateway refused the password login of role {0}: its account is {1}.", role,
                    account.isEmpty() ? "unknown" : "disabled or lacks " + ClientAdmission.CLIENT_ROLE);
            return new PasswordAdmission.Refused(ErrorMessage.error("E-DDC-74")
                    .message("password authentication failed for user {{role}}", role)
                    .mitigation("Check the user name and the password, and ask the administrator whether your "
                            + "account may log in through the gateway.")
                    .toString());
        }
        final CompletableFuture<String> sessionEnd = new CompletableFuture<>();
        this.sessions.compute(role, (name, open) -> {
            final Set<CompletableFuture<String>> roleSessions = open == null ? ConcurrentHashMap.newKeySet() : open;
            roleSessions.add(sessionEnd);
            return roleSessions;
        });
        sessionEnd.whenComplete((message, ended) -> this.sessions.computeIfPresent(role, (name, open) -> {
            open.remove(sessionEnd);
            return open.isEmpty() ? null : open;
        }));
        return new PasswordAdmission.Admitted(sessionEnd);
    }

    /**
     * Checks the account of every role with an open password session on this instance once, and ends the sessions
     * of an account that was disabled, removed, or lost the gateway's client role; a repeated check changes nothing.
     *
     * @return how many sessions it ended
     * @throws IdentityProviderUnavailableException when the identity provider cannot be asked: no session is ended
     */
    // [impl -> dsn~postgresql-authorizes-keycloak-admits~1]
    public int endRefusedPasswordSessions() throws IdentityProviderUnavailableException {
        if (this.admission == ClientAdmission.NONE) {
            return 0;
        }
        int ended = 0;
        for (final String role : Set.copyOf(this.sessions.keySet())) {
            if (!admitted(this.accounts.account(role))) {
                final String reason = ErrorMessage.error("E-DDC-76")
                        .message("The account of role {{role}} may no longer log in through the gateway, so the "
                                + "gateway ended the session.", role)
                        .mitigation("Ask the administrator to enable the account and give it ddc-gateway-client, "
                                + "then log in again.")
                        .toString();
                for (final CompletableFuture<String> session : Set.copyOf(this.sessions.getOrDefault(role, Set.of()))) {
                    if (session.complete(reason)) {
                        ++ended;
                    }
                }
            }
        }
        return ended;
    }

    private boolean admitted(final Optional<ClientAccount> account) {
        return account.map(found -> this.admission.admits(found.enabled(), found.roles())).orElse(false);
    }
}
