package io.github.skyglass.ddc.testsupport;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.MountableFile;

import com.github.dockerjava.api.model.Container;

/**
 * The one real Keycloak of the machine's tests, with the realm {@code ddc} of {@code config/keycloak/realm-ddc.json}
 * (ADR-35, ADR-61). Every test JVM finds it by its container name and a label with the hash of its configuration (the
 * image, the realm file, and the environment), under a {@link BuildLock}, and a stale one is replaced: Testcontainers'
 * reuse hash differs between JVMs once a host port is exposed. It is on {@link TestNetwork} as {@code keycloak}, and its
 * tokens name the {@link #issuer()} that containers on that network reach.
 */
public final class KeycloakFixture {
    /** The container's name, by which every test JVM finds it. */
    public static final String CONTAINER_NAME = "ddc-test-keycloak";
    /** The label with the hash of the container's configuration. */
    public static final String CONFIGURATION_LABEL = "io.github.skyglass.ddc.test-keycloak.configuration";
    /** The container's name on {@link TestNetwork}. */
    public static final String NETWORK_ALIAS = "keycloak";

    static final Path CONFIG = Path.of("../config/keycloak");

    private static final String REALM_FILE = "realm-ddc.json";
    private static final String USERS = "/users/";
    private static final String CLIENTS = "/clients";
    private static final int PORT = 8080;
    private static final int HTTPS_PORT = 8443;
    private static final String CERTIFICATE = "/opt/keycloak/conf/server.pem";
    private static final String CERTIFICATE_KEY = "/opt/keycloak/conf/server.key";
    private static final String CONTENT_TYPE = "Content-Type";
    private static final String JSON = "application/json";
    private static final String ADMIN = "admin";
    private static final Duration STARTUP_TIMEOUT = Duration.ofMinutes(3);
    private static final Duration ANSWER_TIMEOUT = Duration.ofSeconds(5);
    private static final String PINNED_KEY = "test-pinned-rsa";
    private static final String FORM = "application/x-www-form-urlencoded";
    /** The form field of a person's password, and the grant type that sends one. */
    private static final String PASSWORD = "password";
    private static final String USERNAME = "username";
    private static final String CLIENT_ID = "client_id";
    private static final String GRANT_TYPE = "grant_type";
    private static final String CLIENT_JSON = "{\"clientId\":\"";
    private static final Pattern FORM_ACTION = Pattern.compile("<form[^>]*action=\"([^\"]+)\"");
    private static final Pattern ID = Pattern.compile("\"id\":\"([^\"]+)\"");
    private static final List<String> SECRETS = List.of("BANK_APP_SECRET", "PAYMENTS_FEED_SECRET",
            "STATEMENT_WORKER_SECRET", "REPORTING_JOB_SECRET", "DDC_GATEWAY_ADMISSION_SECRET", "ADA_PASSWORD",
            "OLGA_PASSWORD", "ARIA_PASSWORD", "BEN_PASSWORD", "NOEL_PASSWORD");

    private final String mappedHost;
    private final int mappedPort;

    KeycloakFixture(final String mappedHost, final int mappedPort) {
        this.mappedHost = mappedHost;
        this.mappedPort = mappedPort;
    }

    /**
     * @return the issuer that the realm's tokens name, as containers on {@link TestNetwork} reach it: over HTTPS with
     *         the {@link TestCertificateAuthority}'s certificate, as libpq's OAuth flow requires
     */
    public static String issuer() {
        return hostname() + "/realms/ddc";
    }

    private static String hostname() {
        return "https://%s:%d".formatted(NETWORK_ALIAS, HTTPS_PORT);
    }

    /** @return the shared Keycloak, started or found on first use */
    public static KeycloakFixture shared() {
        return Holder.KEYCLOAK;
    }

    /**
     * A test-only value of a placeholder of the realm file, the same in every run, so that the configuration hash and
     * the container stay the same. It guards only a local test container.
     *
     * @param name a client, a person, or {@code admin}
     * @return its secret or password
     */
    public static String secret(final String name) {
        return UUID.nameUUIDFromBytes(("ddc-test-" + name).getBytes(StandardCharsets.UTF_8)).toString();
    }

    /**
     * @param client a confidential client of the realm, such as {@code bank-app}
     * @return its secret, the value of its placeholder, such as {@code BANK_APP_SECRET}
     */
    public static String clientSecret(final String client) {
        return secret(placeholder(client, "SECRET"));
    }

    /**
     * @param person a person of the realm, such as {@code ben}
     * @return the person's password, the value of the placeholder, such as {@code BEN_PASSWORD}
     */
    public static String password(final String person) {
        return secret(placeholder(person, "PASSWORD"));
    }

    private static String placeholder(final String name, final String kind) {
        return name.toUpperCase(java.util.Locale.ROOT).replace('-', '_') + "_" + kind;
    }

    /** @return the realm's address for the test JVM, through the mapped port */
    public String realm() {
        return server() + "/realms/ddc";
    }

    /** @return the realm's signing keys, for the test JVM */
    public String jwkSetUri() {
        return realm() + "/protocol/openid-connect/certs";
    }

    /** @return the realm's token endpoint, which a DPoP proof of a token request names */
    public String tokenEndpoint() {
        return tokenEndpointOf(realm());
    }

    /** @return the public key of the pinned signing key, which signs every token of every container */
    public RSAPublicKey signingKey() {
        return (RSAPublicKey) pinnedKeyPair().getPublic();
    }

    /**
     * A token with the claims a test chooses, signed RS256 with the realm's pinned key under its {@code kid}, so that
     * a validator accepts its signature: an expired, foreign, or unmapped token for a refusal test.
     *
     * @param claims the token's claims as a JSON object
     * @return the compact token
     */
    public String signedToken(final String claims) {
        final String header = "{\"alg\":\"RS256\",\"typ\":\"JWT\",\"kid\":\"" + pinnedKeyId() + "\"}";
        final Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        final String content = encoder.encodeToString(header.getBytes(StandardCharsets.UTF_8)) + "."
                + encoder.encodeToString(claims.getBytes(StandardCharsets.UTF_8));
        try {
            final java.security.Signature signature = java.security.Signature.getInstance("SHA256withRSA");
            signature.initSign(pinnedKeyPair().getPrivate());
            signature.update(content.getBytes(StandardCharsets.US_ASCII));
            return content + "." + encoder.encodeToString(signature.sign());
        } catch (final GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }

    /**
     * Approves a device authorization as a person, the way the person would in a browser: opens the verification page
     * with the user code, logs in through Keycloak's form, and grants the access if asked. The pages name the issuer's
     * host, which the test JVM reaches through the mapped port, and Keycloak's cookies are kept by hand, because they
     * are marked secure while the test JVM talks plain HTTP to the mapped port.
     *
     * @param userCode the code a client printed, such as {@code ABCD-EFGH}
     * @param person   a person of the realm, such as {@code ben}
     * @return the text of the last page, which names the outcome
     */
    public String approveDevice(final String userCode, final String person) {
        final Map<String, String> cookies = new TreeMap<>();
        HttpResponse<String> page = browse(realm() + "/device?user_code=" + URLEncoder.encode(userCode,
                StandardCharsets.UTF_8), null, cookies);
        Matcher form = FORM_ACTION.matcher(page.body());
        Map<String, String> fields = deviceFormFields(page.body(), userCode, person);
        for (int step = 0; step < 8 && form.find() && !fields.isEmpty(); step++) {
            final String action = page.uri().resolve(form.group(1).replace("&amp;", "&")).toString();
            page = browse(action, encode(fields), cookies);
            form = FORM_ACTION.matcher(page.body());
            fields = deviceFormFields(page.body(), userCode, person);
        }
        return page.body().replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").strip();
    }

    /** @return the fields that a person fills in on this page of the device flow, none on its last page */
    private static Map<String, String> deviceFormFields(final String page, final String userCode, final String person) {
        final Map<String, String> fields = new TreeMap<>();
        if (page.contains("name=\"username\"")) {
            fields.put(USERNAME, person);
            fields.put(PASSWORD, password(person));
            fields.put("credentialId", "");
        } else if (page.contains("name=\"accept\"")) {
            fields.put("accept", "Yes");
        } else if (page.contains("name=\"device_user_code\"")) {
            fields.put("device_user_code", userCode);
        }
        return fields;
    }

    private HttpResponse<String> browse(final String url, final String form, final Map<String, String> cookies) {
        String next = url;
        String body = form;
        for (int redirect = 0; redirect < 10; redirect++) {
            final HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(next.replace(hostname(), server())));
            if (!cookies.isEmpty()) {
                request.header("Cookie", cookies.entrySet().stream()
                        .map(cookie -> cookie.getKey() + "=" + cookie.getValue()).collect(Collectors.joining("; ")));
            }
            if (body == null) {
                request.GET();
            } else {
                request.header(CONTENT_TYPE, FORM).POST(HttpRequest.BodyPublishers.ofString(body));
            }
            final HttpResponse<String> response = send(request.build());
            for (final String cookie : response.headers().allValues("Set-Cookie")) {
                final String pair = cookie.split(";", 2)[0];
                final int equals = pair.indexOf('=');
                if (equals > 0) {
                    cookies.put(pair.substring(0, equals), pair.substring(equals + 1));
                }
            }
            final Optional<String> location = response.headers().firstValue("Location");
            if (response.statusCode() / 100 != 3 || location.isEmpty()) {
                return response;
            }
            next = URI.create(next.replace(hostname(), server())).resolve(location.get()).toString();
            body = null;
        }
        throw new IllegalStateException("Keycloak redirected too often.");
    }

    private String pinnedKeyId() {
        final String modulus = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(stripSign(signingKey().getModulus().toByteArray()));
        final String keys = send(HttpRequest.newBuilder(URI.create(jwkSetUri())).GET().build()).body();
        final Matcher key = Pattern.compile("\\{[^{}]*\"kid\":\"([^\"]+)\"[^{}]*\"n\":\"" + Pattern.quote(modulus)
                + "\"").matcher(keys);
        if (!key.find()) {
            throw new IllegalStateException("The realm does not publish its pinned key.");
        }
        return key.group(1);
    }

    private static byte[] stripSign(final byte[] magnitude) {
        return magnitude[0] == 0 ? Arrays.copyOfRange(magnitude, 1, magnitude.length) : magnitude;
    }

    /**
     * @param form  the token request's form
     * @param proof a DPoP proof, or {@code null}
     * @return Keycloak's answer
     */
    public HttpResponse<String> requestToken(final Map<String, String> form, final String proof) {
        final HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(tokenEndpoint()))
                .header(CONTENT_TYPE, FORM).POST(HttpRequest.BodyPublishers.ofString(encode(form)));
        if (proof != null) {
            request.header("DPoP", proof);
        }
        return send(request.build());
    }

    /**
     * @param client a confidential client without DPoP, such as {@code bank-app}
     * @return its access token
     */
    public String clientToken(final String client) {
        return field(requestToken(Map.of(GRANT_TYPE, "client_credentials", CLIENT_ID, client, "client_secret",
                clientSecret(client)), null), "access_token");
    }

    /**
     * @param prefix the start of the account's name, followed by a random suffix
     * @param roles  its realm roles
     * @return a new enabled account of the test's own, with a password
     */
    public Account newAccount(final String prefix, final String... roles) {
        final String username = prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
        final String password = UUID.randomUUID().toString();
        final String admin = adminToken();
        expect(201, send(admin("/users", admin).header(CONTENT_TYPE, JSON)
                .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"" + username + "\",\"enabled\":true,"
                        + "\"emailVerified\":true,\"email\":\"" + username + "@example.com\",\"firstName\":\"Test\","
                        + "\"lastName\":\"Account\",\"credentials\":[{\"type\":\"password\",\"value\":\"" + password
                        + "\",\"temporary\":false}]}"))
                .build()), "create the account " + username);
        final Account account = new Account(username, password, subjectOf(username));
        for (final String role : roles) {
            final String representation = send(admin("/roles/" + role, admin).GET().build()).body();
            expect(204, send(admin(USERS + account.subject() + "/role-mappings/realm", admin)
                    .header(CONTENT_TYPE, JSON)
                    .POST(HttpRequest.BodyPublishers.ofString("[" + representation + "]")).build()),
                    "grant " + role + " to " + username);
        }
        return account;
    }

    /**
     * @param username a person of the realm
     * @param password her password
     * @return her refresh token from the public client {@code ddc-console}, with the database scope, as her tool gets it
     */
    public String refreshToken(final String username, final String password) {
        return refreshToken("ddc-console", username, password);
    }

    /**
     * @param clientId a public client of the realm
     * @param username a person of the realm
     * @param password her password
     * @return her refresh token from that client, with the database scope
     */
    public String refreshToken(final String clientId, final String username, final String password) {
        return field(requestToken(Map.of(GRANT_TYPE, PASSWORD, CLIENT_ID, clientId, USERNAME, username,
                PASSWORD, password, "scope", "openid ddc-database"), null), "refresh_token");
    }

    /**
     * @param prefix        the start of the client's ID, followed by a random suffix
     * @param tokenLifespan how long its access tokens live
     * @return a new public client of the test's own, like {@code ddc-console}, whose people get refresh tokens with
     *         their password; it has no secret
     */
    public ServiceClient newPublicClient(final String prefix, final Duration tokenLifespan) {
        final String clientId = prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
        final String admin = adminToken();
        expect(201, send(admin(CLIENTS, admin).header(CONTENT_TYPE, JSON).POST(HttpRequest.BodyPublishers.ofString(
                CLIENT_JSON + clientId + "\",\"enabled\":true,\"publicClient\":true,"
                        + "\"directAccessGrantsEnabled\":true,\"standardFlowEnabled\":false,"
                        + "\"attributes\":{\"access.token.lifespan\":\"" + tokenLifespan.toSeconds() + "\"},"
                        + "\"defaultClientScopes\":[\"ddc-gateway-token\"],\"optionalClientScopes\":[\"ddc-database\"]}"))
                .build()), "create the client " + clientId);
        final Matcher id = ID.matcher(send(admin(CLIENTS + "?clientId=" + clientId, admin).GET().build()).body());
        if (!id.find()) {
            throw new IllegalStateException("The realm has no client " + clientId + ".");
        }
        return new ServiceClient(clientId, "", id.group(1));
    }

    /** @param account a person who logs out everywhere, which revokes her refresh tokens */
    public void logOut(final Account account) {
        expect(204, send(admin(USERS + account.subject() + "/logout", adminToken())
                .POST(HttpRequest.BodyPublishers.noBody()).build()), "log out " + account.username());
    }

    /** @param rotate whether each refresh returns a new refresh token and invalidates the one it used */
    public void rotateRefreshTokens(final boolean rotate) {
        expect(204, send(admin("", adminToken()).header(CONTENT_TYPE, JSON).PUT(HttpRequest.BodyPublishers
                .ofString("{\"revokeRefreshToken\":" + rotate + ",\"refreshTokenMaxReuse\":0}")).build()),
                "rotate refresh tokens " + rotate);
    }

    /** @param account an account of {@link #newAccount(String, String...)}, which the administrator disables */
    public void disable(final Account account) {
        expect(204, send(admin(USERS + account.subject(), adminToken()).header(CONTENT_TYPE, JSON)
                .PUT(HttpRequest.BodyPublishers.ofString("{\"enabled\":false}")).build()),
                "disable " + account.username());
    }

    /** @param account an account of {@link #newAccount(String, String...)}, removed from the realm */
    public void deleteAccount(final Account account) {
        send(admin(USERS + account.subject(), adminToken()).DELETE().build());
    }

    /**
     * @param prefix the start of the client's ID, followed by a random suffix
     * @param roles  the realm roles of its service account
     * @return a new enabled client of the test's own with a secret and a service account, which may ask for the
     *         database scope as {@code payments_feed} does
     */
    public ServiceClient newClient(final String prefix, final String... roles) {
        return newClient(prefix, null, roles);
    }

    /**
     * @param prefix        the start of the client's ID
     * @param tokenLifespan how long the client's access tokens live, or {@code null} for the realm's default
     * @param roles         the realm roles of the client's service account
     * @return a new confidential client with a service account
     */
    public ServiceClient newClient(final String prefix, final Duration tokenLifespan, final String... roles) {
        final String lifespan = tokenLifespan == null ? ""
                : ",\"access.token.lifespan\":\"" + tokenLifespan.toSeconds() + "\"";
        final String clientId = prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
        final String secret = UUID.randomUUID().toString();
        final String admin = adminToken();
        expect(201, send(admin(CLIENTS, admin).header(CONTENT_TYPE, JSON).POST(HttpRequest.BodyPublishers.ofString(
                CLIENT_JSON + clientId + "\",\"enabled\":true,\"publicClient\":false,\"secret\":\"" + secret
                        + "\",\"serviceAccountsEnabled\":true,\"standardFlowEnabled\":false,"
                        + "\"attributes\":{\"dpop.bound.access.tokens\":\"true\"" + lifespan + "},"
                        + "\"defaultClientScopes\":[\"ddc-gateway-token\"],\"optionalClientScopes\":[\"ddc-database\"]}"))
                .build()), "create the client " + clientId);
        final Matcher id = ID.matcher(send(admin(CLIENTS + "?clientId=" + clientId, admin).GET().build()).body());
        if (!id.find()) {
            throw new IllegalStateException("The realm has no client " + clientId + ".");
        }
        final ServiceClient client = new ServiceClient(clientId, secret, id.group(1));
        final Matcher account = ID.matcher(send(admin(CLIENTS + "/" + client.id() + "/service-account-user", admin)
                .GET().build()).body());
        if (!account.find()) {
            throw new IllegalStateException("The client " + clientId + " has no service account.");
        }
        for (final String role : roles) {
            final String representation = send(admin("/roles/" + role, admin).GET().build()).body();
            expect(204, send(admin(USERS + account.group(1) + "/role-mappings/realm", admin)
                    .header(CONTENT_TYPE, JSON)
                    .POST(HttpRequest.BodyPublishers.ofString("[" + representation + "]")).build()),
                    "grant " + role + " to " + clientId);
        }
        return client;
    }

    /** @param client a client of {@link #newClient(String)}, which the administrator disables */
    public void disable(final ServiceClient client) {
        expect(204, send(admin(CLIENTS + "/" + client.id(), adminToken()).header(CONTENT_TYPE, JSON)
                .PUT(HttpRequest.BodyPublishers.ofString(CLIENT_JSON + client.clientId()
                        + "\",\"enabled\":false}")).build()), "disable " + client.clientId());
    }

    /** @param client a client of {@link #newClient(String)}, removed from the realm */
    public void deleteClient(final ServiceClient client) {
        send(admin(CLIENTS + "/" + client.id(), adminToken()).DELETE().build());
    }

    /**
     * @param user a user of the realm, such as {@code ben} or {@code service-account-bank-app}
     * @return its ID, the subject of its tokens
     */
    public String subjectOf(final String user) {
        final String users = send(admin("/users?exact=true&username=" + URLEncoder.encode(user, StandardCharsets.UTF_8),
                adminToken()).GET().build()).body();
        final Matcher id = ID.matcher(users);
        if (!id.find()) {
            throw new IllegalStateException("The realm has no user " + user + ".");
        }
        return id.group(1);
    }

    /**
     * @param path a path of the realm's admin API, such as {@code /users}
     * @return the answer to a {@code GET} as the bootstrap administrator
     */
    public HttpResponse<String> adminGet(final String path) {
        return send(admin(path, adminToken()).GET().build());
    }

    /**
     * An account of a test's own, so that its subject and its failed logins are the test's own too.
     *
     * @param username its name
     * @param password its password
     * @param subject  its ID, the subject of its tokens
     */
    public record Account(String username, String password, String subject) {
    }

    /**
     * A client of a test's own that logs in with its secret.
     *
     * @param clientId its client ID
     * @param secret   its secret
     * @param id       its ID in the realm's admin API
     */
    public record ServiceClient(String clientId, String secret, String id) {
        @Override
        public String toString() {
            return "ServiceClient[clientId=" + clientId + "]";
        }
    }

    /**
     * @param response a token endpoint's or admin API's answer
     * @param name     a text field of its JSON body
     * @return the field's value
     */
    public static String field(final HttpResponse<String> response, final String name) {
        final Matcher matcher = Pattern.compile("\"" + Pattern.quote(name) + "\":\"([^\"]+)\"").matcher(response.body());
        if (response.statusCode() != 200 || !matcher.find()) {
            throw new IllegalStateException("Keycloak answered " + response.statusCode() + " without " + name + ".");
        }
        return matcher.group(1);
    }

    private String server() {
        return "http://%s:%d".formatted(this.mappedHost, this.mappedPort);
    }

    private HttpRequest.Builder admin(final String path, final String token) {
        return HttpRequest.newBuilder(URI.create(server() + "/admin/realms/ddc" + path))
                .header("Authorization", "Bearer " + token);
    }

    private String adminToken() {
        return adminToken(server());
    }

    private static String adminToken(final String server) {
        return field(send(HttpRequest.newBuilder(URI.create(tokenEndpointOf(server + "/realms/master")))
                .header(CONTENT_TYPE, FORM).POST(HttpRequest.BodyPublishers.ofString(encode(Map.of(GRANT_TYPE,
                        PASSWORD, CLIENT_ID, "admin-cli", USERNAME, ADMIN, PASSWORD, secret(ADMIN)))))
                .build()), "access_token");
    }

    private static String tokenEndpointOf(final String realm) {
        return realm + "/protocol/openid-connect/token";
    }

    private static String encode(final Map<String, String> form) {
        return form.entrySet().stream().map(entry -> entry.getKey() + "="
                + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8)).collect(Collectors.joining("&"));
    }

    private static HttpResponse<String> send(final HttpRequest request) {
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private static void expect(final int status, final HttpResponse<String> response, final String what) {
        if (response.statusCode() != status) {
            throw new IllegalStateException("Keycloak did not " + what + ": " + response.statusCode());
        }
    }

    static Map<String, String> environment() {
        final Map<String, String> environment = new TreeMap<>();
        environment.put("KC_BOOTSTRAP_ADMIN_USERNAME", ADMIN);
        environment.put("KC_BOOTSTRAP_ADMIN_PASSWORD", secret(ADMIN));
        // Tokens name the issuer as containers on the test network see it; the test JVM uses the mapped port.
        environment.put("KC_HOSTNAME", hostname());
        environment.put("KC_HOSTNAME_BACKCHANNEL_DYNAMIC", "true");
        // HTTPS for the containers, with the test CA's certificate; the test JVM keeps the mapped HTTP port.
        environment.put("KC_HTTPS_PORT", String.valueOf(HTTPS_PORT));
        environment.put("KC_HTTPS_CERTIFICATE_FILE", CERTIFICATE);
        environment.put("KC_HTTPS_CERTIFICATE_KEY_FILE", CERTIFICATE_KEY);
        environment.put("KC_HTTP_ENABLED", "true");
        // Not read by Keycloak: a renewed certificate changes the configuration hash, so a stale container is replaced.
        environment.put("DDC_TEST_CERTIFICATE_SHA256", certificateHash());
        environment.put("DDC_GATEWAY_UI_URL", "http://localhost:4200");
        for (final String name : SECRETS) {
            environment.put(name, secret(name));
        }
        return environment;
    }

    private static String certificateHash() {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(Files.readAllBytes(TestCertificateAuthority.shared().serverCertificate())));
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (final GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }

    /**
     * @param image       the image
     * @param realm       the realm file's content
     * @param environment the container's environment
     * @return a hash of what the container is made of
     */
    static String configurationHash(final String image, final byte[] realm, final Map<String, String> environment) {
        try {
            final MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(image.getBytes(StandardCharsets.UTF_8));
            digest.update(realm);
            digest.update(new TreeMap<>(environment).toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest.digest()).substring(0, 16);
        } catch (final GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }

    /**
     * The predictable seed is the point: every test container signs with the same key, so cached keys stay valid. The
     * key signs only tokens of local test containers and never ships; the suppressed rule was agreed with the
     * maintainer on 2026-12-08.
     *
     * @return the key pair derived from a fixed seed, the same in every run
     */
    @SuppressWarnings("java:S4347")
    static KeyPair pinnedKeyPair() {
        try {
            final SecureRandom seeded = SecureRandom.getInstance("SHA1PRNG");
            seeded.setSeed("ddc-test-signing-key".getBytes(StandardCharsets.UTF_8));
            final KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048, seeded);
            return generator.generateKeyPair();
        } catch (final GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }

    /**
     * A container can run while its mapped port no longer answers, as when the container runtime lost its port
     * forwarding; such a container is replaced instead of failing every test that needs Keycloak.
     *
     * @return whether the realm answers on the mapped port
     */
    boolean answers() {
        try {
            return HttpClient.newBuilder().connectTimeout(ANSWER_TIMEOUT).build().send(HttpRequest
                    .newBuilder(URI.create(realm())).timeout(ANSWER_TIMEOUT).GET().build(),
                    HttpResponse.BodyHandlers.discarding()).statusCode() == 200;
        } catch (final IOException _) {
            return false;
        } catch (final InterruptedException _) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static final class Holder {
        private static final KeycloakFixture KEYCLOAK = startOrFind();

        // [impl -> dsn~shared-test-database-container~1]
        private static KeycloakFixture startOrFind() {
            final String image = KeycloakImage.name();
            final byte[] realm = readRealm();
            final Map<String, String> environment = environment();
            final String configuration = configurationHash(image, realm, environment);
            final KeycloakFixture keycloak = BuildLock.whileHolding(
                    Path.of(System.getProperty("java.io.tmpdir"), "ddc-test-keycloak.lock"), () -> {
                        final Optional<Container> named = named();
                        if (named.isPresent() && "running".equals(named.get().getState())
                                && configuration.equals(named.get().getLabels().get(CONFIGURATION_LABEL))) {
                            final KeycloakFixture found = new KeycloakFixture(
                                    DockerClientFactory.instance().dockerHostIpAddress(), mappedPort(named.get()));
                            if (found.answers()) {
                                return found;
                            }
                        }
                        named.ifPresent(stale -> DockerClientFactory.instance().client()
                                .removeContainerCmd(stale.getId()).withForce(true).exec());
                        final GenericContainer<?> started = start(image, environment, configuration);
                        return new KeycloakFixture(started.getHost(), started.getMappedPort(PORT));
                    });
            keycloak.pinTheSigningKey();
            return keycloak;
        }

        /**
         * The container outlives the JVM, so that the next test JVM finds it by name; the manage-test-docker skill
         * removes it. The suppressed resource rule was agreed with the maintainer on 2026-12-07 (ADR-35).
         */
        @SuppressWarnings({ "resource", "java:S2095" })
        private static GenericContainer<?> start(final String image, final Map<String, String> environment,
                final String configuration) {
            final GenericContainer<?> container = new GenericContainer<>(image).withExposedPorts(PORT)
                    .withCommand("start-dev", "--import-realm").withNetwork(TestNetwork.shared())
                    .withCopyFileToContainer(MountableFile.forHostPath(CONFIG.resolve(REALM_FILE)),
                            "/opt/keycloak/data/import/" + REALM_FILE)
                    // Keycloak runs as its own user, so the test-only key is readable by all, inside the container.
                    .withCopyFileToContainer(MountableFile.forHostPath(
                            TestCertificateAuthority.shared().serverCertificate(), 0644), CERTIFICATE)
                    .withCopyFileToContainer(MountableFile.forHostPath(
                            TestCertificateAuthority.shared().serverKey(), 0644), CERTIFICATE_KEY)
                    .withEnv(environment).withLabel(CONFIGURATION_LABEL, configuration)
                    .withCreateContainerCmdModifier(command -> command.withName(CONTAINER_NAME))
                    // Keycloak in dev mode imports the realm on start, which can take more than a minute.
                    .waitingFor(Wait.forHttp("/realms/ddc/.well-known/openid-configuration").forPort(PORT)
                            .withStartupTimeout(STARTUP_TIMEOUT))
                    .withReuse(true);
            // exactly the alias keycloak, without the random alias Testcontainers adds otherwise
            container.setNetworkAliases(new ArrayList<>(List.of(NETWORK_ALIAS)));
            container.start();
            return container;
        }

        private static byte[] readRealm() {
            try {
                return Files.readAllBytes(CONFIG.resolve(REALM_FILE));
            } catch (final IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }

        private static Optional<Container> named() {
            return DockerClientFactory.instance().client().listContainersCmd().withShowAll(true)
                    .withNameFilter(List.of(CONTAINER_NAME)).exec().stream()
                    .filter(container -> Arrays.asList(container.getNames()).contains("/" + CONTAINER_NAME))
                    .findFirst();
        }

        private static int mappedPort(final Container container) {
            return Arrays.stream(container.getPorts())
                    .filter(mapping -> mapping.getPrivatePort() != null && mapping.getPrivatePort() == PORT
                            && mapping.getPublicPort() != null)
                    .findFirst().orElseThrow().getPublicPort();
        }
    }

    /**
     * Every container signs with the same key, so signing keys that a client caches stay valid when the container is
     * created again: a key provider with the key derived from a fixed seed and the highest priority, added through the
     * admin API once per container. It exists only in tests; the realm file keeps no private key.
     */
    private void pinTheSigningKey() {
        final String admin = adminToken();
        if (send(admin("/components?name=" + PINNED_KEY, admin).GET().build()).body().contains(PINNED_KEY)) {
            return;
        }
        final String realmId = field(send(HttpRequest.newBuilder(URI.create(server() + "/admin/realms/ddc"))
                .header("Authorization", "Bearer " + admin).GET().build()), "id");
        final String privateKey = Base64.getEncoder().encodeToString(pinnedKeyPair().getPrivate().getEncoded());
        expect(201, send(admin("/components", admin).header(CONTENT_TYPE, JSON)
                .POST(HttpRequest.BodyPublishers.ofString("{\"name\":\"" + PINNED_KEY + "\",\"providerId\":\"rsa\","
                        + "\"providerType\":\"org.keycloak.keys.KeyProvider\",\"parentId\":\"" + realmId + "\","
                        + "\"config\":{\"priority\":[\"1000\"],\"enabled\":[\"true\"],\"active\":[\"true\"],"
                        + "\"algorithm\":[\"RS256\"],\"privateKey\":[\"" + privateKey + "\"]}}"))
                .build()), "pin the signing key");
    }
}
