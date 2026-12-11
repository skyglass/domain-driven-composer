package io.github.skyglass.ddc.gateway;

import java.io.IOException;
import java.math.BigInteger;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.ImageFromDockerfile;
import org.testcontainers.utility.MountableFile;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;
import io.github.skyglass.ddc.testsupport.TestNetwork;

/**
 * CloudBeaver Community Edition with ddc-jdbc, built from the module {@code ddc-cloudbeaver} (ADR-199), on the shared
 * test network, driven through its GraphQL API as its web interface drives it: log in, create a connection with the
 * template, walk the navigator, run a query, read a table into the grid, and add a row from the grid. Demos reuse it
 * to show their results in CloudBeaver.
 */
public final class CloudBeaver implements AutoCloseable {
    /** Where the gateway's CA certificate lies in the container, for the template's {@code sslrootcert}. */
    public static final String CA_CERTIFICATE = "/opt/cloudbeaver/ddc-ca.pem";
    private static final String DRIVER = "ddc:ddc_jdbc";
    private static final int PORT = 8978;
    private static final ObjectMapper JSON = new ObjectMapper();
    private final GenericContainer<?> container;
    private final HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager())
            .connectTimeout(Duration.ofSeconds(10)).build();

    /** Builds the image from the module's Dockerfile, plugin, and the driver's self-contained jar, and starts it. */
    public CloudBeaver() {
        final Path module = Path.of("..", "ddc-cloudbeaver");
        final String adminPassword = "Admin-" + UUID.randomUUID();
        this.container = new GenericContainer<>(new ImageFromDockerfile("ddc-cloudbeaver-test", false)
                .withFileFromPath("Dockerfile", module.resolve("src/main/docker/Dockerfile"))
                .withFileFromPath("ddc-cloudbeaver.jar", jar(module.resolve("target"), "ddc-cloudbeaver-*.jar"))
                .withFileFromPath("ddc-jdbc.jar", jar(Path.of("..", "ddc-jdbc", "target"), "ddc-jdbc-*-all.jar")))
                .withNetwork(TestNetwork.shared())
                .withEnv(Map.of("CB_SERVER_NAME", "ddc-test", "CB_ADMIN_NAME", "cbadmin",
                        "CB_ADMIN_PASSWORD", adminPassword))
                .withCopyFileToContainer(MountableFile.forHostPath(TestCertificateAuthority.shared().caCertificate(),
                        0644), CA_CERTIFICATE) // readable by CloudBeaver's own user
                .withExposedPorts(PORT)
                .waitingFor(Wait.forHttp("/").forPort(PORT).withStartupTimeout(Duration.ofMinutes(3)));
        this.container.start();
        query("mutation { openSession { valid } }", Map.of());
        query("query login($password: Object) { authLogin(provider: \"local\", credentials: {user: \"cbadmin\", "
                + "password: $password}) { authStatus } }", Map.of("password", md5(adminPassword)));
    }

    /**
     * @return the ID of a new connection with the URL template and this login; it is not yet connected
     */
    public String createConnection(final String name, final String url, final String user, final String password) {
        return query("""
                mutation create($config: ConnectionConfig!) {
                  createConnection(projectId: "g_GlobalConfiguration", config: $config) { id }
                }""", Map.of("config", Map.of("name", name, "driverId", DRIVER, "configurationType", "URL",
                "url", url, "authModelId", "native", "credentials", Map.of("userName", user, "userPassword", password),
                "saveCredentials", true)))
                .path("createConnection").path("id").asString();
    }

    /**
     * Connects as CloudBeaver's "Connect" does.
     *
     * @return empty when it connected, otherwise the error CloudBeaver shows
     */
    public Optional<String> connect(final String connectionId) {
        final JsonNode answer = post("""
                mutation connect($id: ID!) { initConnection(id: $id, projectId: "g_GlobalConfiguration") { connected } }
                """, Map.of("id", connectionId));
        if (answer.has("errors")) {
            return Optional.of(answer.path("errors").path(0).path("message").asString());
        }
        return Optional.empty();
    }

    /**
     * Walks the navigator from the connection down to the node of this name, as a person opens the tree.
     *
     * @return the node's path, which opens it in the grid
     */
    public Optional<String> findNode(final String connectionId, final String name) {
        return findNode("", connectionId, name, 7);
    }

    /**
     * Walks from the navigator's root through the shared folders into the connection's own tree, never into another
     * connection's.
     */
    private Optional<String> findNode(final String parent, final String connectionId, final String name,
            final int depth) {
        final JsonNode children = query("query children($parent: ID!) { navNodeChildren(parentPath: $parent) { uri "
                + "name hasChildren } }", Map.of("parent", parent)).path("navNodeChildren");
        final boolean inside = parent.contains(connectionId);
        for (final JsonNode child : children) {
            final String uri = child.path("uri").asString();
            if (inside && name.equals(child.path("name").asString())) {
                return Optional.of(uri);
            }
        }
        if (depth > 0) {
            for (final JsonNode child : children) {
                final String uri = child.path("uri").asString();
                if (child.path("hasChildren").asBoolean() && (inside || uri.contains(connectionId)
                        || !uri.contains("/datasources/"))) {
                    final Optional<String> found = findNode(uri, connectionId, name, depth - 1);
                    if (found.isPresent()) {
                        return found;
                    }
                }
            }
        }
        return Optional.empty();
    }

    /** @return a SQL editor's execution context on the connection */
    public String openEditor(final String connectionId) {
        return query("mutation context($connection: ID!) { sqlContextCreate(projectId: \"g_GlobalConfiguration\", "
                + "connectionId: $connection) { id } }", Map.of("connection", connectionId))
                .path("sqlContextCreate").path("id").asString();
    }

    /** Runs a query in the SQL editor, as its "Execute" does. */
    public Grid execute(final String connectionId, final String contextId, final String sql) {
        final String task = query("""
                mutation run($connection: ID!, $context: ID!, $sql: String!) {
                  asyncSqlExecuteQuery(projectId: "g_GlobalConfiguration", connectionId: $connection,
                    contextId: $context, sql: $sql) { id }
                }""", Map.of("connection", connectionId, "context", contextId, "sql", sql))
                .path("asyncSqlExecuteQuery").path("id").asString();
        return results(connectionId, contextId, task);
    }

    /** Opens a table in the grid, as a double click in the navigator does. */
    public Grid open(final String connectionId, final String contextId, final String nodePath) {
        final String task = query("""
                mutation read($connection: ID!, $context: ID!, $node: ID!) {
                  asyncReadDataFromContainer(projectId: "g_GlobalConfiguration", connectionId: $connection,
                    contextId: $context, containerNodePath: $node) { id }
                }""", Map.of("connection", connectionId, "context", contextId, "node", nodePath))
                .path("asyncReadDataFromContainer").path("id").asString();
        return results(connectionId, contextId, task);
    }

    /** Adds a row in the grid and saves it, as the grid's "Add" and "Save" do. */
    public void addRow(final Grid grid, final List<Object> values) {
        final String task = query("""
                mutation add($connection: ID!, $context: ID!, $results: ID!, $rows: [SQLResultRow!]) {
                  asyncUpdateResultsDataBatch(projectId: "g_GlobalConfiguration", connectionId: $connection,
                    contextId: $context, resultsId: $results, addedRows: $rows) { id }
                }""", Map.of("connection", grid.connectionId(), "context", grid.contextId(), "results",
                grid.resultsId(), "rows", List.of(Map.of("data", values))))
                .path("asyncUpdateResultsDataBatch").path("id").asString();
        finish(task);
    }

    private Grid results(final String connectionId, final String contextId, final String task) {
        finish(task);
        final JsonNode resultSet = query("""
                mutation results($task: ID!) {
                  asyncSqlExecuteResults(taskId: $task) {
                    results { resultSet { id columns { name } rowsWithMetaData { data } } }
                  }
                }""", Map.of("task", task)).path("asyncSqlExecuteResults").path("results").path(0).path("resultSet");
        final List<String> columns = new ArrayList<>();
        // The grid quotes a label that is a keyword of its dialect, such as "owner".
        resultSet.path("columns").forEach(column -> columns.add(column.path("name").asString().replace("\"", "")));
        final List<List<String>> rows = new ArrayList<>();
        for (final JsonNode row : resultSet.path("rowsWithMetaData")) {
            final List<String> values = new ArrayList<>();
            row.path("data").forEach(value -> values.add(value.isNull() ? null : value.asString()));
            rows.add(values);
        }
        return new Grid(connectionId, contextId, resultSet.path("id").asString(), columns, rows);
    }

    private void finish(final String task) {
        final long deadline = System.nanoTime() + Duration.ofSeconds(60).toNanos();
        JsonNode info;
        do {
            info = query("mutation task($id: String!) { asyncTaskInfo(id: $id, removeOnFinish: false) { running "
                    + "error { message } } }", Map.of("id", task)).path("asyncTaskInfo");
            if (System.nanoTime() > deadline) {
                throw new IllegalStateException("CloudBeaver's task " + task + " did not finish in 60 s");
            }
        } while (info.path("running").asBoolean() && pause());
        if (!info.path("error").isNull() && !info.path("error").isMissingNode()) {
            throw new IllegalStateException("CloudBeaver's task failed: " + info.path("error").path("message"));
        }
    }

    private static boolean pause() {
        try {
            Thread.sleep(100);
            return true;
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private JsonNode query(final String query, final Map<String, Object> variables) {
        final JsonNode answer = post(query, variables);
        if (answer.has("errors")) {
            throw new IllegalStateException("CloudBeaver refused: " + answer.path("errors"));
        }
        return answer.path("data");
    }

    private JsonNode post(final String query, final Map<String, Object> variables) {
        final ObjectNode body = JSON.createObjectNode();
        body.put("query", query);
        body.set("variables", JSON.valueToTree(new HashMap<>(variables)));
        final HttpRequest request = HttpRequest.newBuilder(URI.create("http://" + this.container.getHost() + ":"
                + this.container.getMappedPort(PORT) + "/api/gql")).header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(90)).POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        try {
            return JSON.readTree(this.http.send(request, HttpResponse.BodyHandlers.ofString()).body());
        } catch (final IOException exception) {
            throw new IllegalStateException(exception);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    /** CloudBeaver's local login sends the password's MD5 hash in upper-case hexadecimal, as its web interface does. */
    private static String md5(final String password) {
        try {
            final byte[] digest = MessageDigest.getInstance("MD5").digest(password.getBytes(StandardCharsets.UTF_8));
            return String.format("%032X", new BigInteger(1, digest));
        } catch (final NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static Path jar(final Path directory, final String glob) {
        try (DirectoryStream<Path> jars = Files.newDirectoryStream(directory, glob)) {
            for (final Path jar : jars) {
                if (!jar.getFileName().toString().matches(".*-(sources|javadoc)\\.jar")) {
                    return jar;
                }
            }
        } catch (final IOException exception) {
            throw new IllegalStateException(exception);
        }
        throw new IllegalStateException("No " + glob + " in " + directory + "; build the module first");
    }

    @Override
    public void close() {
        this.container.close();
    }

    /**
     * What the grid shows.
     *
     * @param connectionId the connection
     * @param contextId    the editor's execution context
     * @param resultsId    the result set, for edits from the grid
     * @param columns      the column names
     * @param rows         the values, as text
     */
    public record Grid(String connectionId, String contextId, String resultsId, List<String> columns,
            List<List<String>> rows) {
    }
}
