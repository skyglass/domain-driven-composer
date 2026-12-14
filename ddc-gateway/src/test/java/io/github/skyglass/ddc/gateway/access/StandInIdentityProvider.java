package io.github.skyglass.ddc.gateway.access;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import io.github.skyglass.ddc.identity.spi.ClientAccount;
import io.github.skyglass.ddc.identity.spi.IdentityProvider;
import io.github.skyglass.ddc.identity.spi.IdentityProviderUnavailableException;
import io.github.skyglass.ddc.identity.spi.IssuedToken;
import io.github.skyglass.ddc.identity.spi.TokenRefusedException;
import io.github.skyglass.ddc.identity.spi.ValidatedToken;
import io.github.skyglass.ddc.identity.spi.AccessToken;

/**
 * A stand-in of the realm's identity provider: it knows its clients and their secrets, issues their tokens, with the
 * scopes they ask for, and validates them against a clock the test moves. {@code StandInIdentityProviderContractTest}
 * proves that it answers as Keycloak does.
 */
public final class StandInIdentityProvider implements IdentityProvider {
    /** The scope that admits a token to the database (ADR-164). */
    public static final String DATABASE_SCOPE = "ddc-database";

    private final Supplier<Instant> clock;
    private final Map<String, Client> clients = new HashMap<>();
    private final Map<String, Token> tokens = new HashMap<>();
    private final AtomicInteger issued = new AtomicInteger();
    private final AtomicInteger asked = new AtomicInteger();
    private Duration lifetime = Duration.ofMinutes(5);
    private final Map<String, Set<String>> rolesByName = new HashMap<>();
    private final Set<String> disabled = new HashSet<>();
    private boolean unavailable;

    /** @param clock the time now, which decides a token's expiry */
    public StandInIdentityProvider(final Supplier<Instant> clock) {
        this.clock = clock;
    }

    /**
     * @param client the client's ID
     * @return the client's secret; the client is created with a subject of its own the first time
     */
    public String secretOf(final String client) {
        return this.clients.computeIfAbsent(client, id -> new Client(UUID.randomUUID().toString(),
                UUID.randomUUID().toString())).secret();
    }

    /**
     * @param client the client's ID
     * @return the subject of the client's tokens
     */
    public String subjectOf(final String client) {
        secretOf(client);
        return this.clients.get(client).subject();
    }

    /** @param tokenLifetime how long the tokens issued from now on stay valid */
    public void issueTokensFor(final Duration tokenLifetime) {
        this.lifetime = tokenLifetime;
    }

    /**
     * @param client the client's ID
     * @param scopes the scopes the token carries
     * @return the client's access token, as the client gets it from the realm itself
     */
    public String accessToken(final String client, final Set<String> scopes) {
        return issue(subjectOf(client), scopes).token();
    }

    /**
     * @param subject a subject, which may be one no client has
     * @return an access token of that subject with the database's scope
     */
    public String accessTokenOfSubject(final String subject) {
        return issue(subject, Set.of(DATABASE_SCOPE)).token();
    }

    /**
     * @param token an access token
     * @return its subject and scopes, as the database's validator reads them, or {@code null} when it is no token
     */
    public Token claims(final String token) {
        return this.tokens.get(token);
    }

    /**
     * @param name the account, a client or a person
     * @param role the identity provider's role it gets
     */
    public void grant(final String name, final String role) {
        this.rolesByName.computeIfAbsent(name, account -> new HashSet<>()).add(role);
    }

    /**
     * @param name the account
     * @param role the role it loses
     */
    public void withdraw(final String name, final String role) {
        this.rolesByName.computeIfAbsent(name, account -> new HashSet<>()).remove(role);
    }

    /** @param name the account the administrator disables */
    public void disable(final String name) {
        this.disabled.add(name);
    }

    /** @param down whether the identity provider cannot be asked */
    public void unavailable(final boolean down) {
        this.unavailable = down;
    }

    @Override
    public Optional<ClientAccount> account(final String name) throws IdentityProviderUnavailableException {
        this.asked.incrementAndGet();
        if (this.unavailable) {
            throw new IdentityProviderUnavailableException("E-IDP-10: The stand-in cannot be asked.", null);
        }
        return Optional.ofNullable(this.rolesByName.get(name))
                .map(roles -> new ClientAccount(name, !this.disabled.contains(name), roles));
    }

    private Set<String> rolesOfSubject(final String subject) {
        return this.clients.entrySet().stream().filter(client -> client.getValue().subject().equals(subject))
                .findFirst().map(client -> this.rolesByName.getOrDefault(client.getKey(), Set.of())).orElse(Set.of());
    }

    /** @return how many tokens the stand-in issued to the gateway for client secrets */
    public int issuedForSecrets() {
        return this.issued.get();
    }

    /** @return how often the gateway asked the stand-in anything */
    public int asked() {
        return this.asked.get();
    }

    @Override
    public ValidatedToken validate(final String token) throws TokenRefusedException {
        this.asked.incrementAndGet();
        final Token claims = this.tokens.get(token);
        if (claims == null) {
            throw new TokenRefusedException("E-IDP-1: The password is no signed access token.");
        }
        if (!claims.expiry().isAfter(this.clock.get())) {
            throw new TokenRefusedException("E-IDP-3: The token of subject " + claims.subject() + " has expired.");
        }
        return new ValidatedToken(claims.subject(), claims.expiry(), rolesOfSubject(claims.subject()));
    }

    @Override
    public IssuedToken tokenFor(final String clientId, final String secret) throws TokenRefusedException {
        this.asked.incrementAndGet();
        final Client client = this.clients.get(clientId);
        if (client == null || !client.secret().equals(secret) || this.disabled.contains(clientId)) {
            throw new TokenRefusedException("E-IDP-4: The realm refused client " + clientId + ".");
        }
        this.issued.incrementAndGet();
        final Token token = issue(client.subject(), Set.of(DATABASE_SCOPE));
        return new IssuedToken(AccessToken.of(token.token()), token.subject(), token.expiry(),
                rolesOfSubject(token.subject()));
    }

    private Token issue(final String subject, final Set<String> scopes) {
        final Token token = new Token("stand-in-token-" + UUID.randomUUID(), subject, scopes,
                this.clock.get().plus(this.lifetime));
        this.tokens.put(token.token(), token);
        return token;
    }

    private record Client(String secret, String subject) {
    }

    /**
     * An issued token's claims.
     *
     * @param token   the token
     * @param subject its subject
     * @param scopes  its scopes
     * @param expiry  its expiry
     */
    public record Token(String token, String subject, Set<String> scopes, Instant expiry) {
    }
}
