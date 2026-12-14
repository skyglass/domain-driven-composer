package io.github.skyglass.ddc.gateway.access;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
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
import io.github.skyglass.ddc.identity.spi.RefreshToken;
import io.github.skyglass.ddc.identity.spi.RefreshedToken;
import io.github.skyglass.ddc.identity.spi.TokenKind;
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
    private static final String REFRESH = "stand-in-refresh-";
    private static final String BOUND_REFRESH = "stand-in-bound-refresh-";

    private final Supplier<Instant> clock;
    private final Map<String, Client> clients = new HashMap<>();
    private final Map<String, Token> tokens = new HashMap<>();
    private final AtomicInteger issued = new AtomicInteger();
    private final AtomicInteger asked = new AtomicInteger();
    private Duration lifetime = Duration.ofMinutes(5);
    private final Map<String, Set<String>> rolesByName = new HashMap<>();
    private final Set<String> disabled = new HashSet<>();
    private boolean unavailable;
    private final Map<String, String> refreshTokens = new HashMap<>();
    private final List<String> refreshedWith = new ArrayList<>();
    private boolean rotating;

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

    /**
     * @param name the person or client, created with a subject of its own the first time
     * @return a new refresh token of its, with the database's scope, as its tool gets it from the realm
     */
    public String refreshToken(final String name) {
        subjectOf(name);
        final String token = REFRESH + UUID.randomUUID();
        this.refreshTokens.put(token, name);
        return token;
    }

    /** @return a refresh token bound with DPoP to the key of a tool, which nobody else can renew */
    public String boundRefreshToken() {
        return BOUND_REFRESH + UUID.randomUUID();
    }

    /** @param rotate whether each refresh returns a new refresh token and invalidates the one it used */
    public void rotateRefreshTokens(final boolean rotate) {
        this.rotating = rotate;
    }

    /** @param name the person who logs out, which revokes every refresh token of hers */
    public void logOut(final String name) {
        this.refreshTokens.values().removeIf(name::equals);
    }

    /** @return the refresh tokens the gateway refreshed with, in order */
    public List<String> refreshedWith() {
        return List.copyOf(this.refreshedWith);
    }

    @Override
    public TokenKind kind(final String password) {
        if (password.startsWith(BOUND_REFRESH)) {
            return TokenKind.BOUND_REFRESH_TOKEN;
        }
        return password.startsWith(REFRESH) ? TokenKind.REFRESH_TOKEN : TokenKind.ACCESS_TOKEN;
    }

    @Override
    public RefreshedToken refresh(final RefreshToken refreshToken) throws TokenRefusedException {
        this.asked.incrementAndGet();
        this.refreshedWith.add(refreshToken.value());
        final String name = this.refreshTokens.get(refreshToken.value());
        if (name == null || this.disabled.contains(name)) {
            throw new TokenRefusedException("E-IDP-13: The realm refused the refresh token.");
        }
        String next = refreshToken.value();
        if (this.rotating) {
            this.refreshTokens.remove(next);
            next = refreshToken(name);
        }
        final Token token = issue(subjectOf(name), Set.of(DATABASE_SCOPE));
        return new RefreshedToken(new IssuedToken(AccessToken.of(token.token()), token.subject(), token.expiry(),
                rolesOfSubject(token.subject())), RefreshToken.of(next));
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
