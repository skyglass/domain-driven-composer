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
import java.util.Map;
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
import com.nimbusds.jose.util.JSONObjectUtils;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import io.github.skyglass.ddc.errors.ErrorMessage;
import io.github.skyglass.ddc.identity.spi.AccessToken;
import io.github.skyglass.ddc.identity.spi.IdentityProvider;
import io.github.skyglass.ddc.identity.spi.IssuedToken;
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

    private final String issuer;
    private final URI realm;
    private final String scope;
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
        return new ValidatedToken(claims.getSubject(), expiry);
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
        final URI tokenEndpoint = endpoint("token");
        final String form = Map.of("grant_type", "client_credentials", "client_id", clientId, "client_secret", secret,
                "scope", this.scope).entrySet().stream()
                .map(entry -> entry.getKey() + "=" + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        final HttpResponse<String> response = send(HttpRequest.newBuilder(tokenEndpoint).timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/x-www-form-urlencoded").header("DPoP", proof(tokenEndpoint))
                .POST(HttpRequest.BodyPublishers.ofString(form)).build());
        if (response.statusCode() != OK) {
            throw new TokenRefusedException(ErrorMessage.error("E-IDP-4")
                    .message("Keycloak refused the client {{client}} with status {{status}}.", clientId,
                            response.statusCode())
                    .mitigation("Check that the client exists, is enabled, and that its secret is current.")
                    .toString());
        }
        try {
            final String token = JSONObjectUtils.getString(JSONObjectUtils.parse(response.body()), "access_token");
            final JWTClaimsSet claims = SignedJWT.parse(token).getJWTClaimsSet();
            return new IssuedToken(AccessToken.of(token), claims.getSubject(), claims.getExpirationTime().toInstant());
        } catch (final ParseException exception) {
            throw unreachable(exception);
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

    /** The realm's keys and when they were fetched, replaced together. */
    private record FetchedKeys(JWKSet keys, Instant fetched) {
    }
}
