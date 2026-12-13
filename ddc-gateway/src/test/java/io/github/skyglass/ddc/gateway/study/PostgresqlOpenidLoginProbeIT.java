package io.github.skyglass.ddc.gateway.study;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.skyglass.ddc.testsupport.FreshDatabaseSetup;
import io.github.skyglass.ddc.testsupport.KeycloakFixture;
import io.github.skyglass.ddc.testsupport.PostgresqlOpenidImage;
import io.github.skyglass.ddc.testsupport.SharedTestDatabase;
import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;
import io.github.skyglass.ddc.testsupport.TestNetwork;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.containers.output.OutputFrame;
import org.testcontainers.containers.startupcheck.OneShotStartupCheckStrategy;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.utility.DockerImageName;

/**
 * Answers what a token login to PostgreSQL 18 rests on (probe-postgresqls-openid-login): PostgreSQL with Percona's
 * validator module checks Keycloak's tokens of the shared realm, maps their subject to a role, and that role's grants
 * decide. pgx logs in through a token callback, through the verified recording proxy, once per token: real ones of the
 * realm, and ones signed with the realm's pinned key that are expired, foreign, unmapped, for another audience, or
 * tampered with. The results and the recorded messages are written to {@code target/postgresql-openid/results.md}.
 */
@Tag("ReverseProxy")
@Tag("Slow")
class PostgresqlOpenidLoginProbeIT {
    private static final Path OUTPUT = Path.of("target", "postgresql-openid");
    private static final String RESOURCES = "/io/github/skyglass/ddc/gateway/study/postgresql-openid/";
    private static final String CONTAINER_HOST = "host.testcontainers.internal";
    private static final String DATABASE_SCOPE = "ddc-database";
    /** Where an image of Debian looks for the extra certificates that {@code update-ca-certificates} trusts. */
    private static final String TRUSTED_CA = "/usr/local/share/ca-certificates/ddc-test-ca.crt";
    private static final String TRUST_CA = "update-ca-certificates >/dev/null 2>&1 && ";
    private static final String PSQL_DEVICE_FLOW = "psql-device-flow";
    private static final String PSYCOPG_DEVICE_FLOW = "psycopg-device-flow";
    private static final java.util.regex.Pattern USER_CODE = java.util.regex.Pattern
            .compile("enter the code: ([A-Z0-9-]+)");
    /** The token of the session case expires this long after it is signed, after the probe is built and has logged in. */
    private static final int SESSION_TOKEN_SECONDS = 60;
    /** The session case waits this long after its login, past its token's expiry, before its statements. */
    private static final int SESSION_WAIT_SECONDS = 70;
    private final Map<String, String> results = new LinkedHashMap<>();
    /** The device-flow case whose client runs now, from its {@code STEP} line. */
    private volatile String deviceCase = "";

    @Test
    @SuppressWarnings("resource") // closed in the finally block
    void answersWhatATokenLoginRestsOn() throws Exception {
        Files.createDirectories(OUTPUT);
        final KeycloakFixture keycloak = KeycloakFixture.shared();
        final String bankApp = keycloak.subjectOf("service-account-bank-app");
        final TestCertificateAuthority authority = TestCertificateAuthority.shared();
        final PostgreSQLContainer postgresql = new PostgreSQLContainer(DockerImageName
                .parse(PostgresqlOpenidImage.name()).asCompatibleSubstituteFor("postgres"))
                .withNetwork(TestNetwork.shared())
                .withCopyToContainer(Transferable.of(Files.readAllBytes(authority.serverCertificate()), 0644),
                        "/certs/server.pem")
                .withCopyToContainer(Transferable.of(Files.readAllBytes(authority.serverKey()), 0600),
                        "/certs/server.key")
                .withCopyToContainer(Transferable.of(Files.readAllBytes(authority.caCertificate()), 0644), TRUSTED_CA)
                .withCopyToContainer(Transferable.of(hba(), 0644), "/certs/pg_hba.conf")
                .withCopyToContainer(Transferable.of("ddc " + bankApp + " bank_app\nddc "
                        + keycloak.subjectOf("ben") + " ben\n", 0644), "/certs/pg_ident.conf")
                .withCreateContainerCmdModifier(command -> command.withEntrypoint("sh", "-c",
                        TRUST_CA + "install -o postgres -g postgres -m 0600 /certs/server.key /var/lib/postgresql/server.key "
                                + "&& exec docker-entrypoint.sh \"$0\" \"$@\""))
                .withCommand("postgres", "-c", "ssl=on", "-c", "ssl_cert_file=/certs/server.pem", "-c",
                        "ssl_key_file=/var/lib/postgresql/server.key", "-c", "hba_file=/certs/pg_hba.conf", "-c",
                        "ident_file=/certs/pg_ident.conf", "-c", "oauth_validator_libraries=pg_oidc_validator");
        postgresql.start();
        RecordingPostgresqlProxy proxy = null;
        try {
            final FreshDatabaseSetup setup = FreshDatabaseSetup.guide();
            assertThat(postgresql.execInContainer("psql", "-v", "ON_ERROR_STOP=1", "-U", postgresql.getUsername(),
                    "-d", postgresql.getDatabaseName(), "-c", setup.script("dba", Map.of("DBA", SharedTestDatabase.DBA,
                            "PASSWORD", postgresql.getPassword(), "DATABASE", postgresql.getDatabaseName())))
                    .getExitCode()).isZero();
            assertThat(postgresql.execInContainer("psql", "-v", "ON_ERROR_STOP=1", "-U", SharedTestDatabase.DBA,
                    "-d", postgresql.getDatabaseName(), "-c", String.join("\n",
                            setup.script("client-login-with-token", Map.of("ROLE", "bank_app")),
                            setup.script("client-login-with-token", Map.of("ROLE", "ben")),
                            "CREATE TABLE granted (amount int);", "CREATE TABLE withheld (amount int);",
                            setup.script("client-reads-table", Map.of("TABLE", "granted", "ROLE", "bank_app")),
                            setup.script("client-reads-table", Map.of("TABLE", "granted", "ROLE", "ben"))))
                    .getExitCode()).isZero();
            proxy = RecordingPostgresqlProxy.start(postgresql.getHost(), postgresql.getMappedPort(5432),
                    authority.serverKeystore(), authority.keystorePassword(),
                    new RecordingPostgresqlProxy.Verification(authority.caCertificate(), "localhost"));
            SharedTestDatabase.exposeHostPorts(proxy.port());
            pgx(proxy, postgresql, tokens(keycloak, bankApp), authority);
            deviceFlows(proxy, postgresql, keycloak, authority);
        } finally {
            if (proxy != null) {
                proxy.close();
            }
            Files.writeString(OUTPUT.resolve("postgresql.log"), postgresql.getLogs());
            postgresql.stop();
            writeReport(proxy);
        }
        assertThat(this.results).containsEntry("bank-app", "ok bank_app read denied calls=1")
                .containsEntry("other-audience", "ok bank_app read denied calls=1")
                .containsEntry("session-outlives-token", "ok bank_app read denied calls=1")
                .containsEntry(PSQL_DEVICE_FLOW, "ok ben read denied")
                .containsEntry(PSYCOPG_DEVICE_FLOW, "ok ben read denied");
        for (final String refused : List.of("bank-app-without-scope", "statement-worker", "expired", "foreign-issuer",
                "unmapped-subject", "tampered")) {
            assertThat(this.results.get(refused)).as(refused).startsWith("refused ");
        }
    }

    private static String hba() {
        return """
                local all all trust
                hostssl all test all scram-sha-256
                hostssl all all all oauth issuer=%s scope="%s" map=ddc
                hostnossl all all all reject
                """.formatted(KeycloakFixture.issuer(), DATABASE_SCOPE);
    }

    /** @return each case's token: the realm's own, and ones signed with its pinned key that a validator must judge */
    private static Map<String, String> tokens(final KeycloakFixture keycloak, final String bankApp) {
        final Map<String, String> tokens = new LinkedHashMap<>();
        final String withScope = KeycloakFixture.field(keycloak.requestToken(Map.of("grant_type",
                "client_credentials", "client_id", "bank-app", "client_secret", KeycloakFixture.clientSecret("bank-app"),
                "scope", DATABASE_SCOPE), null), "access_token");
        tokens.put("bank-app", withScope);
        tokens.put("bank-app-without-scope", keycloak.clientToken("bank-app"));
        tokens.put("statement-worker", keycloak.clientToken("statement-worker"));
        final long now = Instant.now().getEpochSecond();
        tokens.put("other-audience", keycloak.signedToken(claims(KeycloakFixture.issuer(), bankApp, "elsewhere",
                now + 300)));
        tokens.put("session-outlives-token", keycloak.signedToken(claims(KeycloakFixture.issuer(), bankApp,
                "account", now + SESSION_TOKEN_SECONDS)));
        tokens.put("expired", keycloak.signedToken(claims(KeycloakFixture.issuer(), bankApp, "account", now - 60)));
        tokens.put("foreign-issuer", keycloak.signedToken(claims("http://elsewhere.example/realms/ddc", bankApp,
                "account", now + 300)));
        tokens.put("unmapped-subject", keycloak.signedToken(claims(KeycloakFixture.issuer(),
                UUID.randomUUID().toString(), "account", now + 300)));
        tokens.put("tampered", withScope.substring(0, withScope.length() - 4)
                + (withScope.endsWith("AAAA") ? "BBBB" : "AAAA"));
        return tokens;
    }

    private static String claims(final String issuer, final String subject, final String audience,
            final long expiry) {
        return "{\"iss\":\"%s\",\"sub\":\"%s\",\"aud\":\"%s\",\"azp\":\"bank-app\",\"scope\":\"%s\",\"iat\":%d,\"exp\":%d}"
                .formatted(issuer, subject, audience, DATABASE_SCOPE, expiry - 300, expiry);
    }

    private void pgx(final RecordingPostgresqlProxy proxy, final PostgreSQLContainer postgresql,
            final Map<String, String> tokens, final TestCertificateAuthority authority) throws IOException {
        final StringBuilder cases = new StringBuilder();
        GenericContainer<?> container = new GenericContainer<>("golang:1.25").withEnv("GOTELEMETRY", "off")
                .withEnv("GOFLAGS", "-mod=mod");
        for (final Map.Entry<String, String> token : tokens.entrySet()) {
            container = container.withCopyToContainer(Transferable.of(token.getValue()), "/probe/" + token.getKey());
            cases.append(token.getKey()).append(" /probe/").append(token.getKey()).append(' ')
                    .append("session-outlives-token".equals(token.getKey()) ? SESSION_WAIT_SECONDS : 0).append('\n');
        }
        final String command = "cd /probe && go mod init probe >/dev/null 2>&1 && go get github.com/jackc/pgx/v5@latest "
                + ">/dev/null 2>&1 && go build -o probe . && echo VERSION pgx $(go list -m -f '{{.Version}}' "
                + "github.com/jackc/pgx/v5) && ./probe " + CONTAINER_HOST + " " + proxy.port() + " "
                + postgresql.getDatabaseName() + " /probe/root.pem";
        try (GenericContainer<?> probe = container
                .withCopyToContainer(Transferable.of(resource("probe.go")), "/probe/probe.go")
                .withCopyToContainer(Transferable.of(cases.toString()), "/probe/cases")
                .withCopyToContainer(Transferable.of(Files.readAllBytes(authority.caCertificate())), "/probe/root.pem")
                .withCommand("sh", "-c", command).withLogConsumer(frame -> follow(proxy, frame))
                .withStartupCheckStrategy(new OneShotStartupCheckStrategy().withTimeout(Duration.ofMinutes(10)))
                .withStartupAttempts(2)) {
            probe.start();
        }
    }

    /**
     * psql, then psycopg, log in as the person ben through the console's device flow: libpq asks Keycloak for a device
     * code and prints it, the test approves it as ben, as a person would in a browser, and libpq polls for the token
     * and logs in. Both use the image's libpq with {@code libpq-oauth}; psycopg is Debian's, built on that libpq.
     */
    private void deviceFlows(final RecordingPostgresqlProxy proxy, final PostgreSQLContainer postgresql,
            final KeycloakFixture keycloak, final TestCertificateAuthority authority) throws IOException {
        final String connection = ("host=%s port=%d dbname=%s user=ben sslmode=verify-full sslrootcert=/probe/root.pem "
                + "oauth_issuer=%s oauth_client_id=ddc-console").formatted(CONTAINER_HOST, proxy.port(),
                        postgresql.getDatabaseName(), KeycloakFixture.issuer());
        final String command = TRUST_CA + "echo VERSION psql $(psql --version | cut -d' ' -f3)"
                + deviceCase(PSQL_DEVICE_FLOW, "psql \"$CONNECTION\" -At -f /probe/device.sql")
                + " && apt-get update -qq >/dev/null 2>&1 && apt-get install -y -qq python3-psycopg >/dev/null 2>&1"
                + " && echo VERSION psycopg $(python3 -c 'import psycopg; print(psycopg.__version__, "
                + "\"libpq\", psycopg.pq.version())')"
                + deviceCase(PSYCOPG_DEVICE_FLOW, "python3 -u /probe/device.py \"$CONNECTION\"");
        try (GenericContainer<?> clients = new GenericContainer<>(DockerImageName.parse(PostgresqlOpenidImage.name()))
                .withNetwork(TestNetwork.shared()).withEnv("CONNECTION", connection)
                .withCopyToContainer(Transferable.of(Files.readAllBytes(authority.caCertificate()), 0644), TRUSTED_CA)
                .withCopyToContainer(Transferable.of(Files.readAllBytes(authority.caCertificate())), "/probe/root.pem")
                .withCopyToContainer(Transferable.of(resource("device.sql")), "/probe/device.sql")
                .withCopyToContainer(Transferable.of(resource("device.py")), "/probe/device.py")
                .withCopyToContainer(Transferable.of(resource("verdict.sh")), "/probe/verdict.sh")
                .withCreateContainerCmdModifier(create -> create.withEntrypoint("sh", "-c", command))
                .withLogConsumer(frame -> followDevice(proxy, keycloak, frame))
                .withStartupCheckStrategy(new OneShotStartupCheckStrategy().withTimeout(Duration.ofMinutes(6)))) {
            clients.start();
        }
    }

    /** @return the shell steps of one device-flow case: its label, its client's output, and its verdict */
    private static String deviceCase(final String name, final String client) {
        return " && echo STEP " + name + " && sleep 1 && " + client + " 2>&1 | tee /probe/" + name
                + " | sed -u 's/^/OUT /'; echo RESULT " + name + " $(sh /probe/verdict.sh /probe/" + name + ")";
    }

    /** Labels each case's recordings, and approves the device code its client prints, as ben, while it polls. */
    private void followDevice(final RecordingPostgresqlProxy proxy, final KeycloakFixture keycloak,
            final OutputFrame frame) {
        for (final String line : frame.getUtf8String().split("\n")) {
            final String text = line.strip();
            final java.util.regex.Matcher code = USER_CODE.matcher(text);
            if (text.startsWith("STEP ")) {
                this.deviceCase = text.substring(5);
                proxy.label("device/" + this.deviceCase);
            } else if (code.find()) {
                final String name = this.deviceCase;
                remember(name + " prompt", text.substring(4));
                Thread.ofVirtual().start(() -> {
                    try {
                        final String page = keycloak.approveDevice(code.group(1), "ben");
                        remember(name + " approval", page.substring(0, Math.min(page.length(), 60)));
                    } catch (final RuntimeException exception) {
                        remember(name + " approval", "failed: " + exception);
                    }
                });
            } else if (text.startsWith("OUT ")) {
                remember(this.deviceCase + " output " + this.results.size(), text.substring(4));
            } else if (text.startsWith("RESULT ")) {
                final String[] parts = text.split(" ", 3);
                remember(parts[1], parts.length > 2 ? parts[2] : "");
            } else if (text.startsWith("VERSION ")) {
                remember("version " + text.split(" ")[1], text.substring(8));
            }
        }
    }

    private void follow(final RecordingPostgresqlProxy proxy, final OutputFrame frame) {
        for (final String line : frame.getUtf8String().split("\n")) {
            final String text = line.strip();
            if (text.startsWith("STEP ")) {
                proxy.label("pgx/" + text.substring(5));
            } else if (text.startsWith("RESULT ")) {
                final String[] parts = text.split(" ", 3);
                remember(parts[1], parts.length > 2 ? parts[2] : "");
            } else if (text.startsWith("VERSION ")) {
                remember("version", text.substring(8));
            }
        }
    }

    private synchronized void remember(final String key, final String value) {
        this.results.put(key, value);
    }

    private void writeReport(final RecordingPostgresqlProxy proxy) throws IOException {
        final StringBuilder report = new StringBuilder("# PostgreSQL OpenID login probe\n\n");
        final List<String> labels = new ArrayList<>(this.results.keySet());
        for (final String key : labels) {
            report.append("* ").append(key).append(": ").append(this.results.get(key)).append('\n');
            if (proxy == null) {
                continue;
            }
            final List<RecordingPostgresqlProxy.Recording> recordings = new ArrayList<>(proxy.recordings("pgx/" + key));
            recordings.addAll(proxy.recordings("device/" + key));
            for (final RecordingPostgresqlProxy.Recording recording : recordings) {
                final PostgresqlTranscript transcript = PostgresqlTranscript.of(recording.clientBytes(),
                        recording.serverBytes());
                report.append("  * #").append(recording.number()).append(": offered ")
                        .append(transcript.offeredMechanisms()).append("; chosen ").append(transcript.chosenMechanism())
                        .append("; authenticated ").append(transcript.authenticated()).append("; errors ")
                        .append(transcript.errors()).append('\n');
            }
        }
        Files.writeString(OUTPUT.resolve("results.md"), report.toString());
    }

    private static byte[] resource(final String name) throws IOException {
        try (InputStream input = PostgresqlOpenidLoginProbeIT.class.getResourceAsStream(RESOURCES + name)) {
            if (input == null) {
                throw new IOException("Missing probe resource " + name);
            }
            return new String(input.readAllBytes(), StandardCharsets.UTF_8).getBytes(StandardCharsets.UTF_8);
        }
    }
}
