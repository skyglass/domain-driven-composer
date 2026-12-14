package io.github.skyglass.ddc.gateway.access;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.Map;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import io.github.skyglass.ddc.testsupport.FreshDatabaseSetup;
import io.github.skyglass.ddc.testsupport.KeycloakFixture;
import io.github.skyglass.ddc.testsupport.PostgresqlOpenidImage;
import io.github.skyglass.ddc.testsupport.SharedTestDatabase;
import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;
import io.github.skyglass.ddc.testsupport.TestNetwork;

/**
 * The DBA fixture of token logins: PostgreSQL 18 with its OpenID validator (ADR-164), set up as the DBA's guide says,
 * on the test network beside the shared Keycloak. {@code pg_hba.conf} lets {@code ben} log in with his password and every
 * other role with a token of the realm that carries the scope {@code ddc-database}; {@code pg_ident.conf} maps the
 * subjects of the clients {@code bank-app} and {@code payments_feed} to their roles; {@code bank_app} may read
 * {@code granted}, not {@code withheld}, and each of {@code bank_app} and {@code ben} has a schema of its own for the compatibility kit's tables. One container per test JVM, started on first use; the shared database stays as
 * it is.
 */
public final class OpenidReferenceDatabase {
    private static final String ADMISSION_CLIENT = "ddc-gateway-admission";
    /** The reference that names this database in the gateway's configuration. */
    public static final String REFERENCE = "tokens";
    /** The password of the role {@code ben}. */
    public static final String BEN_PASSWORD = "ben-" + java.util.UUID.randomUUID();
    /** The scope that admits a token to the database. */
    public static final String DATABASE_SCOPE = "ddc-database";

    private static final String TRUSTED_CA = "/usr/local/share/ca-certificates/ddc-test-ca.crt";

    private OpenidReferenceDatabase() {
    }

    /** @param registry the gateway's properties, which get the reference {@code tokens} and the realm */
    public static void register(final DynamicPropertyRegistry registry) {
        final PostgreSQLContainer database = Holder.DATABASE;
        registry.add("ddc.gateway.references." + REFERENCE + ".url", () -> "postgresql://localhost:"
                + database.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT) + "/" + database.getDatabaseName());
        registry.add("ddc.gateway.identity.issuer", KeycloakFixture::issuer);
        registry.add("ddc.gateway.identity.realm-url", () -> KeycloakFixture.shared().realm());
        registry.add("ddc.gateway.identity.admission-client", () -> ADMISSION_CLIENT);
        registry.add("ddc.gateway.identity.admission-secret", OpenidReferenceDatabase::admissionSecret);
    }

    /** @return a mounted file with the admission client's secret, readable by this user only */
    private static String admissionSecret() {
        try {
            final Path file = Files.createTempFile("ddc-admission-", ".secret",
                    PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
            file.toFile().deleteOnExit();
            Files.writeString(file, KeycloakFixture.clientSecret(ADMISSION_CLIENT));
            return "file:" + file;
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /**
     * A person of the test's own who logs in with a database password: an account in the realm with the given roles,
     * and a role of the same name and password that may read {@code granted} (the names start with {@code pat-}).
     *
     * @param roles the account's realm roles
     * @return the account, whose name and password are the role's
     */
    public static KeycloakFixture.Account newPasswordPerson(final String... roles) {
        final KeycloakFixture.Account account = KeycloakFixture.shared().newAccount("pat", roles);
        final String role = '"' + account.username() + '"';
        try {
            psql(Holder.DATABASE, SharedTestDatabase.DBA, String.join("\n",
                    setup("client-login-with-password", Map.of("ROLE", role, "PASSWORD", account.password())),
                    setup("client-reads-table", Map.of("TABLE", "granted", "ROLE", role))));
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
        return account;
    }

    /**
     * A client of the test's own that logs in with its secret: a confidential client with {@code ddc-gateway-client},
     * a token role of the same name that may read {@code granted}, and its subject mapped to that role.
     *
     * @param tokenLifespan how long the client's access tokens live
     * @return the client, whose ID is the role
     */
    public static KeycloakFixture.ServiceClient newSecretClient(final Duration tokenLifespan) {
        final KeycloakFixture keycloak = KeycloakFixture.shared();
        final KeycloakFixture.ServiceClient client = keycloak.newClient("feed", tokenLifespan, "ddc-gateway-client");
        tokenRole(client.clientId(), keycloak.subjectOf("service-account-" + client.clientId()));
        return client;
    }

    /**
     * A person of the test's own who logs in with her tokens: an account with {@code ddc-gateway-client}, a token role
     * of the same name that may read {@code granted}, and her subject mapped to that role.
     *
     * @return the account, whose name is the role
     */
    public static KeycloakFixture.Account newTokenPerson() {
        final KeycloakFixture.Account account = KeycloakFixture.shared().newAccount("tok", "ddc-gateway-client");
        tokenRole(account.username(), account.subject());
        return account;
    }

    /** The user guide's setup of a token role, and the DBA's mapping of its subject in {@code pg_ident.conf}. */
    private static void tokenRole(final String name, final String subject) {
        final String role = '"' + name + '"';
        final PostgreSQLContainer database = Holder.DATABASE;
        try {
            psql(database, SharedTestDatabase.DBA, String.join("\n",
                    setup("client-login-with-token", Map.of("ROLE", role)),
                    setup("client-reads-table", Map.of("TABLE", "granted", "ROLE", role))));
            final var mapped = database.execInContainer("sh", "-c", "printf 'ddc %s %s\\n' \"$0\" \"$1\" >> "
                    + "/certs/pg_ident.conf", subject, name);
            if (mapped.getExitCode() != 0) {
                throw new IllegalStateException("The DBA's mapping failed: " + mapped.getStderr());
            }
            psql(database, database.getUsername(), "SELECT pg_reload_conf();");
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    /**
     * @param sql a query, run by the DBA directly on the database
     * @return its rows, one line each, with {@code |} between the columns
     */
    public static String queryAsDba(final String sql) {
        final PostgreSQLContainer database = Holder.DATABASE;
        try {
            final var answer = database.execInContainer("psql", "-v", "ON_ERROR_STOP=1", "-At", "-U",
                    database.getUsername(), "-d", database.getDatabaseName(), "-c", sql);
            if (answer.getExitCode() != 0) {
                throw new IllegalStateException("The DBA's query failed: " + answer.getStderr());
            }
            return answer.getStdout().strip();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    @SuppressWarnings("resource") // one container per test JVM, removed by Testcontainers when the JVM ends
    private static PostgreSQLContainer start() {
        final KeycloakFixture keycloak = KeycloakFixture.shared();
        final TestCertificateAuthority authority = TestCertificateAuthority.shared();
        try {
            final PostgreSQLContainer database = new PostgreSQLContainer(DockerImageName
                    .parse(PostgresqlOpenidImage.name()).asCompatibleSubstituteFor("postgres"))
                    .withNetwork(TestNetwork.shared())
                    .withCopyToContainer(Transferable.of(Files.readAllBytes(authority.serverCertificate()), 0644),
                            "/certs/server.pem")
                    .withCopyToContainer(Transferable.of(Files.readAllBytes(authority.serverKey()), 0600),
                            "/certs/server.key")
                    .withCopyToContainer(Transferable.of(Files.readAllBytes(authority.caCertificate()), 0644),
                            TRUSTED_CA)
                    .withCopyToContainer(Transferable.of(hba(), 0644), "/certs/pg_hba.conf")
                    .withCopyToContainer(Transferable.of("ddc " + keycloak.subjectOf("service-account-bank-app")
                            + " bank_app\nddc " + keycloak.subjectOf("service-account-payments_feed")
                            + " payments_feed\n", 0644), "/certs/pg_ident.conf")
                    .withCreateContainerCmdModifier(command -> command.withEntrypoint("sh", "-c",
                            "update-ca-certificates >/dev/null 2>&1 && install -o postgres -g postgres -m 0600 "
                                    + "/certs/server.key /var/lib/postgresql/server.key "
                                    + "&& exec docker-entrypoint.sh \"$0\" \"$@\""))
                    .withCommand("postgres", "-c", "ssl=on", "-c", "ssl_cert_file=/certs/server.pem", "-c",
                            "ssl_key_file=/var/lib/postgresql/server.key", "-c", "hba_file=/certs/pg_hba.conf", "-c",
                            "ident_file=/certs/pg_ident.conf", "-c", "oauth_validator_libraries=pg_oidc_validator");
            database.start();
            psql(database, database.getUsername(), setup("dba", Map.of("DBA", SharedTestDatabase.DBA, "PASSWORD",
                    database.getPassword(), "DATABASE", database.getDatabaseName())));
            psql(database, SharedTestDatabase.DBA, String.join("\n",
                    setup("client-login-with-token", Map.of("ROLE", "bank_app")),
                    setup("client-login-with-token", Map.of("ROLE", "payments_feed")),
                    setup("client-login-with-password", Map.of("ROLE", "ben", "PASSWORD", BEN_PASSWORD)),
                    "CREATE TABLE granted (amount int);",
                    "CREATE TABLE withheld (amount int);",
                    setup("client-reads-table", Map.of("TABLE", "granted", "ROLE", "bank_app")),
                    setup("client-reads-table", Map.of("TABLE", "granted", "ROLE", "payments_feed")),
                    setup("client-reads-table", Map.of("TABLE", "granted", "ROLE", "ben")),
                    setup("client-owned-schema", Map.of("SCHEMA", "bank_app", "ROLE", "bank_app")),
                    setup("client-owned-schema", Map.of("SCHEMA", "ben", "ROLE", "ben"))));
            return database;
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    /** The user guide's database setup, as the DBA runs it (ADR-59); the two tables are the test's own. */
    // [itest -> dsn~dba-provides-identities~1]
    private static String setup(final String part, final Map<String, String> values) {
        return FreshDatabaseSetup.guide().script(part, values);
    }

    private static void psql(final PostgreSQLContainer database, final String user, final String sql)
            throws IOException, InterruptedException {
        final var run = database.execInContainer("psql", "-v", "ON_ERROR_STOP=1", "-U", user, "-d",
                database.getDatabaseName(), "-c", sql);
        if (run.getExitCode() != 0) {
            throw new IllegalStateException("The DBA's setup failed: " + run.getStderr());
        }
    }

    private static String hba() {
        return """
                local all all trust
                hostssl all test all scram-sha-256
                hostssl all ben all scram-sha-256
                hostssl all /^pat- all scram-sha-256
                hostssl all all all oauth issuer=%s scope="%s" map=ddc
                hostnossl all all all reject
                """.formatted(KeycloakFixture.issuer(), DATABASE_SCOPE);
    }

    static final class Holder {
        static final PostgreSQLContainer DATABASE = start();
    }
}
