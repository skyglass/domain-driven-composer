package io.github.skyglass.ddc.gateway.study;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import io.github.skyglass.ddc.testsupport.SharedTestDatabase;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Records the plain values of {@code DatabaseMetaData} as PostgreSQL's own driver answers them on the supported
 * PostgreSQL, into the file the JDBC driver serves for the provider {@code postgresql}
 * (connect-with-the-jdbc-driver). It runs only on demand, after a driver or database upgrade.
 */
@Tag("Benchmark")
class DatabaseMetadataProbeIT {
    private static final Path RECORDED = Path.of("..", "ddc-jdbc", "src", "main", "resources", "io", "github",
            "skyglass", "ddc", "jdbc", "postgresql-database-metadata.properties");
    /** The values that come from the connection or the driver itself, not from the database. */
    private static final Set<String> OWN = Set.of("getURL", "getUserName", "isReadOnly", "getDriverName",
            "getDriverVersion", "getDriverMajorVersion", "getDriverMinorVersion", "getConnection", "getRowIdLifetime");

    @Test
    void recordsThePlainValuesOfPostgresqlsDriver() throws Exception {
        final var container = SharedTestDatabase.container();
        try (Connection connection = DriverManager.getConnection(SharedTestDatabase.verifiedJdbcUrl(),
                container.getUsername(), container.getPassword())) {
            final DatabaseMetaData metadata = connection.getMetaData();
            final List<String> lines = new ArrayList<>();
            lines.add("# Recorded by DatabaseMetadataProbeIT from " + metadata.getDriverName() + " "
                    + metadata.getDriverVersion() + " on " + metadata.getDatabaseProductName() + " "
                    + metadata.getDatabaseProductVersion() + "; do not edit, record again.");
            for (final Method method : plainMethods()) {
                lines.add(method.getName() + "=" + escaped(String.valueOf(method.invoke(metadata))));
            }
            lines.add("getTableTypes=" + escaped(String.join(",", tableTypes(metadata))));
            Files.write(RECORDED, lines, StandardCharsets.ISO_8859_1);
            assertThat(lines).anyMatch(line -> line.startsWith("getDatabaseProductName=PostgreSQL"));
        }
    }

    private static List<Method> plainMethods() {
        final List<Method> methods = new ArrayList<>();
        for (final Method method : DatabaseMetaData.class.getMethods()) {
            final Class<?> type = method.getReturnType();
            if (method.getParameterCount() == 0 && !Modifier.isStatic(method.getModifiers())
                    && !OWN.contains(method.getName()) && (type == boolean.class || type == int.class
                            || type == long.class || type == String.class)) {
                methods.add(method);
            }
        }
        methods.sort(Comparator.comparing(Method::getName));
        return methods;
    }

    private static List<String> tableTypes(final DatabaseMetaData metadata) throws SQLException {
        final List<String> types = new ArrayList<>();
        try (ResultSet rows = metadata.getTableTypes()) {
            while (rows.next()) {
                types.add(rows.getString(1));
            }
        }
        return types;
    }

    private static String escaped(final String value) {
        final StringBuilder text = new StringBuilder();
        for (final char next : value.toCharArray()) {
            switch (next) {
                case '\\' -> text.append("\\\\");
                case '\n' -> text.append("\\n");
                case '=' -> text.append("\\=");
                case ':' -> text.append("\\:");
                default -> text.append(next < 0x20 || next > 0x7e ? String.format("\\u%04x", (int) next)
                        : String.valueOf(next));
            }
        }
        return text.toString();
    }
}
