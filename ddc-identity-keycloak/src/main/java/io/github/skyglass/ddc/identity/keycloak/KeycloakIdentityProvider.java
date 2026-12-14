package io.github.skyglass.ddc.identity.keycloak;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import javax.net.ssl.SSLContext;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.factories.DefaultJWSVerifierFactory;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyType;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jose.util.JSONArrayUtils;
import com.nimbusds.jose.util.JSONObjectUtils;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.JWTParser;
import com.nimbusds.jwt.SignedJWT;

import io.github.skyglass.ddc.errors.ErrorMessage;
import io.github.skyglass.ddc.identity.spi.AccessToken;
import io.github.skyglass.ddc.identity.spi.ClientAccount;
import io.github.skyglass.ddc.identity.spi.IdentityProvider;
import io.github.skyglass.ddc.identity.spi.IdentityProviderSettings.AdmissionClient;
import io.github.skyglass.ddc.identity.spi.IdentityProviderUnavailableException;
import io.github.skyglass.ddc.identity.spi.IssuedToken;
import io.github.skyglass.ddc.identity.spi.RefreshToken;
import io.github.skyglass.ddc.identity.spi.RefreshedToken;
import io.github.skyglass.ddc.identity.spi.TokenKind;
import io.github.skyglass.ddc.identity.spi.TokenRefusedException;
import io.github.skyglass.ddc.identity.spi.ValidatedToken;

/**
 * Keycloak as the identity provider (ADR-61): checks a token's signature with the realm's keys, its issuer, and its
 * expiry, and issues a client's token for its ID and secret. A client whose tokens Keycloak binds by DPoP gets its token
 * with a proof of a key generated for the request; the database ignores the binding.
 */
public final class KeycloakIdentityProvider implements IdentityProvider {
    /** A key ID the cached keys do not know is fetched again at most this often, so a forged one cannot flood Keycloak. */
    private static final Duration REFETCH_INTERVAL = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);
    private static final int OK = 200;
    private static final String TOKEN = "token";
    private static final String ACCESS_TOKEN = "access_token";
    private static final String CONTENT_TYPE = "Content-Type";
    private static final String FORM = "application/x-www-form-urlencoded";
    private static final long RENEWAL_MARGIN_SECONDS = 30;

    private final String issuer;
    private final URI realm;
    private final String scope;
    private final AdmissionClient admission;
    private final AtomicReference<AdmissionToken> admissionToken = new AtomicReference<>(
            new AdmissionToken(AccessToken.of(""), Instant.MIN));
    private final Clock clock;
    private final HttpClient http;
    private final AtomicReference<FetchedKeys> keys = new AtomicReference<>(new FetchedKeys(new JWKSet(), Instant.MIN));

    /**
     * @param issuer the issuer the realm's tokens name
     * @param realm  the realm's address, as the gateway reaches it, such as {@code https://keycloak:8443/realms/ddc}
     * @param tls    the TLS that verifies Keycloak's certificate
     * @param scope  the scope of the database, which a client's token is issued with
     * @param clock  the clock that decides the expiry
     */
    public KeycloakIdentityProvider(final String issuer, final URI realm, final SSLContext tls, final String scope,
            final Clock clock) {
        this(issuer, realm, tls, scope, clock, AdmissionClient.NONE);
    }

    /**
     * @param issuer    the issuer the realm's tokens name
     * @param realm     the realm's address, as the gateway reaches it, such as {@code https://keycloak:8443/realms/ddc}
     * @param tls       the TLS that verifies Keycloak's certificate
     * @param scope     the scope of the database, which a client's token is issued with
     * @param clock     the clock that decides the expiry
     * @param admission the gateway's client that looks client accounts up ({@code view-users} only)
     */
    @SuppressWarnings("java:S107") // one setting each
    public KeycloakIdentityProvider(final String issuer, final URI realm, final SSLContext tls, final String scope,
            final Clock clock, final AdmissionClient admission) {
        this.admission = admission;
        this.issuer = issuer;
        this.realm = realm;
        this.scope = scope;
        this.clock = clock;
        this.http = HttpClient.newBuilder().sslContext(tls).connectTimeout(REQUEST_TIMEOUT).build();
    }

    @Override
    // [impl -> dsn~pluggable-openid-provider~1]
    public ValidatedToken validate(final String token) throws TokenRefusedException {
        final SignedJWT jwt;
        final JWTClaimsSet claims;
        try {
            jwt = SignedJWT.parse(token);
            claims = jwt.getJWTClaimsSet();
        } catch (final ParseException exception) {
            throw refused("E-IDP-1", "The password is no signed access token.", exception);
        }
        verify(jwt);
        if (!this.issuer.equals(claims.getIssuer())) {
            throw new TokenRefusedException(ErrorMessage.error("E-IDP-2")
                    .message("The token's issuer {{issuer}} is not the realm's.", claims.getIssuer())
                    .mitigation("Get the token from the realm the gateway is configured with.").toString());
        }
        final Instant expiry = claims.getExpirationTime() == null ? null : claims.getExpirationTime().toInstant();
        if (expiry == null || !expiry.isAfter(this.clock.instant())) {
            throw new TokenRefusedException(ErrorMessage.error("E-IDP-3")
                    .message("The token of subject {{subject}} has expired.", claims.getSubject())
                    .mitigation("Get a new token before logging in.").toString());
        }
        return new ValidatedToken(claims.getSubject(), expiry, realmRoles(claims));
    }

    private void verify(final SignedJWT jwt) throws TokenRefusedException {
        try {
            final JWK key = key(jwt.getHeader().getKeyID());
            final Key publicKey = key.getKeyType() == KeyType.EC ? key.toECKey().toECPublicKey()
                    : key.toRSAKey().toRSAPublicKey();
            if (!jwt.verify(new DefaultJWSVerifierFactory().createJWSVerifier(jwt.getHeader(), publicKey))) {
                throw refused("E-IDP-6", "The token's signature is wrong.", null);
            }
        } catch (final JOSEException exception) {
            throw refused("E-IDP-7", "The token's signature cannot be checked.", exception);
        }
    }

    private JWK key(final String keyId) throws TokenRefusedException {
        final FetchedKeys cached = this.keys.get();
        JWK key = cached.keys().getKeyByKeyId(keyId);
        if (key == null && this.clock.instant().isAfter(cached.fetched().plus(REFETCH_INTERVAL))) {
            final FetchedKeys fetched = new FetchedKeys(fetchKeys(), this.clock.instant());
            this.keys.set(fetched);
            key = fetched.keys().getKeyByKeyId(keyId);
        }
        if (key == null) {
            throw refused("E-IDP-8", "The realm has no key with the token's key ID.", null);
        }
        return key;
    }

    private JWKSet fetchKeys() throws TokenRefusedException {
        final HttpResponse<String> response = send(HttpRequest.newBuilder(endpoint("certs")).timeout(REQUEST_TIMEOUT)
                .GET().build());
        try {
            return JWKSet.parse(response.body());
        } catch (final ParseException exception) {
            throw unreachable(exception);
        }
    }

    @Override
    // [impl -> dsn~pluggable-openid-provider~1]
    public IssuedToken tokenFor(final String clientId, final String secret) throws TokenRefusedException {
        final URI tokenEndpoint = endpoint(TOKEN);
        final String form = Map.of("grant_type", "client_credentials", "client_id", clientId, "client_secret", secret,
                "scope", this.scope).entrySet().stream()
                .map(entry -> entry.getKey() + "=" + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        final HttpResponse<String> response = send(HttpRequest.newBuilder(tokenEndpoint).timeout(REQUEST_TIMEOUT)
                .header(CONTENT_TYPE, FORM).header("DPoP", proof(tokenEndpoint))
                .POST(HttpRequest.BodyPublishers.ofString(form)).build());
        if (response.statusCode() != OK) {
            throw new TokenRefusedException(ErrorMessage.error("E-IDP-4")
                    .message("Keycloak refused the client {{client}} with status {{status}}.", clientId,
                            response.statusCode())
                    .mitigation("Check that the client exists, is enabled, and that its secret is current.")
                    .toString());
        }
        try {
            final String token = JSONObjectUtils.getString(JSONObjectUtils.parse(response.body()), ACCESS_TOKEN);
            final JWTClaimsSet claims = SignedJWT.parse(token).getJWTClaimsSet();
            return new IssuedToken(AccessToken.of(token), claims.getSubject(), claims.getExpirationTime().toInstant(),
                    realmRoles(claims));
        } catch (final ParseException exception) {
            throw unreachable(exception);
        }
    }

    @Override
    // [impl -> dsn~identity-provider-classifies-a-token~1]
    public TokenKind kind(final String password) {
        try {
            final JWTClaimsSet claims = JWTParser.parse(password).getJWTClaimsSet();
            final Object type = claims.getClaim("typ");
            if (!"Refresh".equals(type) && !"Offline".equals(type)) {
                return TokenKind.ACCESS_TOKEN;
            }
            return claims.getClaim("cnf") == null ? TokenKind.REFRESH_TOKEN : TokenKind.BOUND_REFRESH_TOKEN;
        } catch (final ParseException _) {
            return TokenKind.ACCESS_TOKEN;
        }
    }

    @Override
    // [impl -> dsn~identity-provider-classifies-a-token~1]
    public RefreshedToken refresh(final RefreshToken refreshToken) throws TokenRefusedException {
        final String client = issuingClient(refreshToken);
        if (client == null) {
            throw refused("E-IDP-14", "The refresh token names no client of the realm.", null);
        }
        final String form = "grant_type=refresh_token&client_id=" + URLEncoder.encode(client, StandardCharsets.UTF_8)
                + "&refresh_token=" + URLEncoder.encode(refreshToken.value(), StandardCharsets.UTF_8);
        final HttpResponse<String> response = send(HttpRequest.newBuilder(endpoint(TOKEN)).timeout(REQUEST_TIMEOUT)
                .header(CONTENT_TYPE, FORM)
                .POST(HttpRequest.BodyPublishers.ofString(form)).build());
        if (response.statusCode() != OK) {
            throw new TokenRefusedException(ErrorMessage.error("E-IDP-13")
                    .message("Keycloak refused the refresh token of client {{client}} with status {{status}}.", client,
                            response.statusCode())
                    .mitigation("Log in again with a new refresh token: this one expired, was revoked, or its session "
                            + "ended, or its account is disabled.")
                    .toString());
        }
        try {
            final Map<String, Object> body = JSONObjectUtils.parse(response.body());
            final String token = JSONObjectUtils.getString(body, ACCESS_TOKEN);
            final String next = JSONObjectUtils.getString(body, "refresh_token");
            final JWTClaimsSet claims = SignedJWT.parse(token).getJWTClaimsSet();
            return new RefreshedToken(new IssuedToken(AccessToken.of(token), claims.getSubject(),
                    claims.getExpirationTime().toInstant(), realmRoles(claims)),
                    next == null ? refreshToken : RefreshToken.of(next));
        } catch (final ParseException exception) {
            throw unreachable(exception);
        }
    }

    /** @return the client that issued the refresh token, from its unverified {@code azp}, or {@code null} */
    private static String issuingClient(final RefreshToken refreshToken) {
        try {
            return JWTParser.parse(refreshToken.value()).getJWTClaimsSet().getStringClaim("azp");
        } catch (final ParseException _) {
            return null;
        }
    }

    /** @return a DPoP proof (RFC 9449) of a key generated for this request */
    private String proof(final URI tokenEndpoint) throws TokenRefusedException {
        try {
            final ECKey key = new ECKeyGenerator(Curve.P_256).generate();
            final SignedJWT proof = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.ES256)
                    .type(new JOSEObjectType("dpop+jwt")).jwk(key.toPublicJWK()).build(),
                    new JWTClaimsSet.Builder().jwtID(UUID.randomUUID().toString()).claim("htm", "POST")
                            .claim("htu", tokenEndpoint.toString()).claim("iat", this.clock.instant().getEpochSecond()).build());
            proof.sign(new ECDSASigner(key));
            return proof.serialize();
        } catch (final JOSEException exception) {
            throw refused("E-IDP-9", "The DPoP proof cannot be signed.", exception);
        }
    }

    private HttpResponse<String> send(final HttpRequest request) throws TokenRefusedException {
        try {
            return this.http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (final IOException exception) {
            throw unreachable(exception);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw unreachable(exception);
        }
    }

    private URI endpoint(final String name) {
        return URI.create(this.realm + "/protocol/openid-connect/" + name);
    }

    private TokenRefusedException unreachable(final Exception cause) {
        return new TokenRefusedException(ErrorMessage.error("E-IDP-5")
                .message("Keycloak at {{realm}} cannot be asked.", this.realm)
                .mitigation("Check that Keycloak runs and that the gateway trusts its certificate.").toString(), cause);
    }

    private static TokenRefusedException refused(final String code, final String message, final Exception cause) {
        return new TokenRefusedException(ErrorMessage.error(code).message(message)
                .mitigation("Get a token from the gateway's realm and give it unchanged as the password.").toString(),
                cause);
    }

    /** @return the realm roles the token carries in {@code realm_access.roles} */
    static Set<String> realmRoles(final JWTClaimsSet claims) {
        try {
            final Map<String, Object> access = claims.getJSONObjectClaim("realm_access");
            final Object roles = access == null ? null : access.get("roles");
            final Set<String> names = new HashSet<>();
            if (roles instanceof final List<?> list) {
                list.forEach(role -> names.add(String.valueOf(role)));
            }
            return names;
        } catch (final ParseException _) {
            return Set.of();
        }
    }

    @Override
    // [impl -> dsn~postgresql-authorizes-keycloak-admits~1]
    public Optional<ClientAccount> account(final String name) throws IdentityProviderUnavailableException {
        final URI admin = URI.create(this.realm.toString().replace("/realms/", "/admin/realms/"));
        final List<Object> users = array(admin(URI.create(admin + "/users?exact=true&briefRepresentation=true&username="
                + URLEncoder.encode(name, StandardCharsets.UTF_8))));
        for (final Object user : users) {
            if (user instanceof final Map<?, ?> found && name.equalsIgnoreCase(String.valueOf(found.get("username")))) {
                final Set<String> roles = array(admin(URI.create(admin + "/users/" + found.get("id")
                        + "/role-mappings/realm/composite"))).stream().filter(Map.class::isInstance)
                        .map(role -> String.valueOf(((Map<?, ?>) role).get("name"))).collect(Collectors.toSet());
                return Optional.of(new ClientAccount(name, Boolean.TRUE.equals(found.get("enabled")), roles));
            }
        }
        return Optional.empty();
    }

    private String admin(final URI uri) throws IdentityProviderUnavailableException {
        final HttpResponse<String> response = sendAdmin(HttpRequest.newBuilder(uri).timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Bearer " + admissionToken()).GET().build());
        if (response.statusCode() != OK) {
            throw adminUnavailable("Keycloak answered the account lookup with status " + response.statusCode() + ".",
                    null);
        }
        return response.body();
    }

    private String admissionToken() throws IdentityProviderUnavailableException {
        if (!this.admission.configured()) {
            throw adminUnavailable("No client to look accounts up with is configured.", null);
        }
        final AdmissionToken current = this.admissionToken.get();
        if (current.renewAt().isAfter(this.clock.instant())) {
            return current.token().value();
        }
        final String form = "grant_type=client_credentials&client_id="
                + URLEncoder.encode(this.admission.clientId(), StandardCharsets.UTF_8) + "&client_secret="
                + URLEncoder.encode(this.admission.secret().get(), StandardCharsets.UTF_8);
        final HttpResponse<String> response = sendAdmin(HttpRequest.newBuilder(endpoint(TOKEN))
                .timeout(REQUEST_TIMEOUT).header(CONTENT_TYPE, FORM)
                .POST(HttpRequest.BodyPublishers.ofString(form)).build());
        if (response.statusCode() != OK) {
            throw adminUnavailable("Keycloak refused the admission client with status " + response.statusCode() + ".",
                    null);
        }
        try {
            final Map<String, Object> body = JSONObjectUtils.parse(response.body());
            final String token = JSONObjectUtils.getString(body, ACCESS_TOKEN);
            final long lifetime = JSONObjectUtils.getLong(body, "expires_in");
            this.admissionToken.set(new AdmissionToken(AccessToken.of(token),
                    this.clock.instant().plusSeconds(Math.max(0, lifetime - RENEWAL_MARGIN_SECONDS))));
            return token;
        } catch (final ParseException exception) {
            throw adminUnavailable("Keycloak's token answer cannot be read.", exception);
        }
    }

    private static List<Object> array(final String body) throws IdentityProviderUnavailableException {
        try {
            return JSONArrayUtils.parse(body);
        } catch (final ParseException exception) {
            throw new IdentityProviderUnavailableException(ErrorMessage.error("E-IDP-11")
                    .message("Keycloak's account answer cannot be read.")
                    .mitigation("Check that the gateway's realm address points at Keycloak.").toString(), exception);
        }
    }

    private HttpResponse<String> sendAdmin(final HttpRequest request) throws IdentityProviderUnavailableException {
        try {
            return this.http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (final IOException exception) {
            throw adminUnavailable("Keycloak at " + this.realm + " cannot be asked.", exception);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw adminUnavailable("The account lookup was interrupted.", exception);
        }
    }

    private static IdentityProviderUnavailableException adminUnavailable(final String reason, final Exception cause) {
        return new IdentityProviderUnavailableException(ErrorMessage.error("E-IDP-10")
                .message("The gateway cannot look a client's account up: {{reason}}", reason)
                .mitigation("Check that Keycloak runs, that ddc.gateway.identity.admission-client and its secret name "
                        + "the gateway's admission client, and that its service account holds view-users.")
                .toString(), cause);
    }

    /** The admission client's token and when to renew it. */
    private record AdmissionToken(AccessToken token, Instant renewAt) {
    }

    /** The realm's keys and when they were fetched, replaced together. */
    private record FetchedKeys(JWKSet keys, Instant fetched) {
    }
}
