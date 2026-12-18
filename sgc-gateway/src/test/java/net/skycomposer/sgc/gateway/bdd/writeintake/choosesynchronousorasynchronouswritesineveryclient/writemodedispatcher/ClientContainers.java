package net.skycomposer.sgc.gateway.bdd.writeintake.choosesynchronousorasynchronouswritesineveryclient.writemodedispatcher;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.testcontainers.containers.Container;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;

import net.skycomposer.sgc.gateway.TestProtocolConnector;
import net.skycomposer.sgc.testsupport.SharedTestDatabase;
import net.skycomposer.sgc.testsupport.TestCertificateAuthority;

/**
 * The Python and the Go client of Rewind Bank, each in a container of its official image that installs its driver
 * once per JVM and then runs one write per call, through the gateway's protocol connector on this machine, verified
 * against the test CA. Each call prints one JSON line.
 */
final class ClientContainers {
    /** The host name under which a container reaches this machine; the test certificate names it. */
    static final String HOST = "host.testcontainers.internal";
    /** The pinned psycopg version. */
    static final String PSYCOPG_VERSION = "3.3.9";
    /** The pinned pgx version. */
    static final String PGX_VERSION = "v5.13.0";

    private static final String RESOURCES = "/net/skycomposer/sgc/gateway/bdd/writeintake/writemodedispatcher/";
    private static final Duration INSTALL = Duration.ofMinutes(5);
    private static GenericContainer<?> python;
    private static GenericContainer<?> go;

    private ClientContainers() {
    }

    /**
     * @param language {@code python} or {@code go}
     * @param password the teller's password of the scenario
     * @param args     the client's arguments after the connection: the action, the statement, and the row to read
     * @return the client's JSON line
     */
    static synchronized String run(final String language, final String password, final List<String> args) {
        final GenericContainer<?> client = "python".equals(language) ? python() : go();
        final List<String> command = new ArrayList<>("python".equals(language) ? List.of("python", "/client/client.py")
                : List.of("/client/run"));
        command.addAll(List.of(HOST, String.valueOf(TestProtocolConnector.port()), "rewind-bank", "teller", password));
        command.addAll(args);
        try {
            final Container.ExecResult result = client.execInContainer(command.toArray(String[]::new));
            final String out = result.getStdout().strip();
            if (out.isEmpty()) {
                throw new IllegalStateException(language + " client printed nothing: " + result.getStderr());
            }
            return out.lines().reduce((first, second) -> second).orElseThrow();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    /**
     * Runs the user guide's example of the language as a reader would, with its settings in the environment.
     *
     * @param language {@code python} or {@code go}
     * @param password the teller's password of the scenario
     * @param transfer the row of the synchronous write; the asynchronous one writes the next
     * @param key      the asynchronous write's idempotency key
     * @return the lines the example printed
     */
    static synchronized List<String> example(final String language, final String password, final int transfer,
            final String key) {
        final GenericContainer<?> client = "python".equals(language) ? python() : go();
        final List<String> command = new ArrayList<>(List.of("env", "SGC_HOST=" + HOST,
                "SGC_PORT=" + TestProtocolConnector.port(), "SGC_USER=teller", "SGC_PASSWORD=" + password,
                "SGC_CA=/client/ca.pem", "TRANSFER_ID=" + transfer, "TRANSFER_KEY=" + key));
        command.addAll("python".equals(language) ? List.of("python", "/client/write_modes.py")
                : List.of("/client/example"));
        try {
            final Container.ExecResult result = client.execInContainer(command.toArray(String[]::new));
            final List<String> lines = new ArrayList<>(result.getStdout().strip().lines().toList());
            if (result.getExitCode() != 0) {
                lines.add("exit " + result.getExitCode() + ": " + result.getStderr().strip());
            }
            return lines;
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private static GenericContainer<?> python() {
        if (python == null) {
            python = start(new GenericContainer<>("python:3.12-slim").withEnv("PIP_DISABLE_PIP_VERSION_CHECK", "1")
                    .withEnv("PIP_ROOT_USER_ACTION", "ignore")
                    .withCopyToContainer(resource("client.py"), "/client/client.py")
                    .withCopyToContainer(resource("write_modes.py"), "/client/write_modes.py")
                    .withCommand("sh", "-c", "pip install -q 'psycopg[binary]==" + PSYCOPG_VERSION
                            + "' && echo READY && exec sleep infinity"));
        }
        return python;
    }

    private static GenericContainer<?> go() {
        if (go == null) {
            go = start(new GenericContainer<>("golang:1.25").withEnv("GOTELEMETRY", "off")
                    .withCopyToContainer(resource("client.go"), "/client/main.go")
                    .withCopyToContainer(resource("write_modes.go"), "/example/main.go").withWorkingDirectory("/client")
                    .withCommand("sh", "-c", "go mod init client >/dev/null 2>&1 && go get github.com/jackc/pgx/v5@"
                            + PGX_VERSION + " >/dev/null 2>&1 && go build -o /client/run . && cd /example "
                            + "&& go mod init example >/dev/null 2>&1 && go get github.com/jackc/pgx/v5@" + PGX_VERSION
                            + " >/dev/null 2>&1 && go build -o /client/example . && echo READY && exec sleep infinity"));
        }
        return go;
    }

    @SuppressWarnings("resource") // runs for the JVM; Testcontainers' reaper removes it
    private static GenericContainer<?> start(final GenericContainer<?> client) {
        SharedTestDatabase.exposeHostPorts(TestProtocolConnector.port());
        try {
            client.withCopyToContainer(Transferable.of(Files.readAllBytes(TestCertificateAuthority.shared()
                    .caCertificate()), 0644), "/client/ca.pem")
                    .waitingFor(Wait.forLogMessage(".*READY.*", 1).withStartupTimeout(INSTALL)).start();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return client;
    }

    private static Transferable resource(final String name) {
        try (var in = ClientContainers.class.getResourceAsStream(RESOURCES + name)) {
            if (in == null) {
                throw new IllegalStateException("missing test resource " + name);
            }
            return Transferable.of(in.readAllBytes(), 0644);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
