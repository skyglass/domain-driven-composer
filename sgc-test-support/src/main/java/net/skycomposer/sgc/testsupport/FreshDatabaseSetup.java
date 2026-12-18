package net.skycomposer.sgc.testsupport;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Applies exactly the SQL of the user guide's page "Set up the database" (ADR-59), so the documented setup is the one
 * the tests prove. Each part of the page is a fenced {@code sql} block after a marker
 * {@code <!-- fresh-database-setup:<part> -->}; its placeholders {@code ${NAME}} are filled from the given values, so a
 * test gives every name of its own. A test applies them in a DBA fixture of its own, as the shared container's DBA
 * without superuser ({@link SharedTestDatabase#asDba()}).
 */
public final class FreshDatabaseSetup {
    /** The user guide page, relative to the repository's root. */
    public static final String PAGE = "doc/user-guide/set-up-the-database.md";
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([A-Z_]+)}");
    private final String text;

    private FreshDatabaseSetup(final String text) {
        this.text = text;
    }

    /** @return the setup of the user guide's page */
    public static FreshDatabaseSetup guide() {
        return of(RepositoryFiles.resolve(PAGE));
    }

    /**
     * @param guide a user guide page
     * @return the setup of that page
     */
    public static FreshDatabaseSetup of(final Path guide) {
        try {
            return new FreshDatabaseSetup(Files.readString(guide));
        } catch (final IOException exception) {
            throw new UncheckedIOException("cannot read the user guide page " + guide, exception);
        }
    }

    /**
     * @param part   the part of the page, for example {@code client-login-with-password}
     * @param values the value of each placeholder
     * @return the part's statements with every placeholder filled, without their closing semicolon
     * @throws IllegalArgumentException if the page has no such part or a placeholder has no value
     */
    public List<String> statements(final String part, final Map<String, String> values) {
        final String marker = "<!-- fresh-database-setup:" + part + " -->";
        final int start = this.text.indexOf(marker);
        if (start < 0) {
            throw new IllegalArgumentException("The user guide has no setup part '" + part + "'.");
        }
        final int open = this.text.indexOf("```sql\n", start);
        final int close = open < 0 ? -1 : this.text.indexOf("\n```", open + 1);
        if (open < 0 || close < 0 || open != start + marker.length() + 1) {
            throw new IllegalArgumentException("The setup part '" + part + "' has no sql block right after its marker.");
        }
        final String block = fill(this.text.substring(open + "```sql\n".length(), close), values, part);
        return split(block).stream().filter(statement -> !statement.isBlank()).map(String::strip).toList();
    }

    /** Splits a block at each semicolon that ends a line, except inside a dollar-quoted body such as a function's. */
    private static List<String> split(final String block) {
        final List<String> statements = new java.util.ArrayList<>();
        final String[] pieces = block.split("\\$\\$", -1);
        StringBuilder current = new StringBuilder();
        for (int index = 0; index < pieces.length; ++index) {
            if (index > 0) {
                current.append("$$");
            }
            if (index % 2 == 1) {
                current.append(pieces[index]);
                continue;
            }
            final String[] parts = pieces[index].split(";\\s*(\\n|$)", -1);
            current.append(parts[0]);
            for (int part = 1; part < parts.length; ++part) {
                statements.add(current.toString());
                current = new StringBuilder(parts[part]);
            }
        }
        statements.add(current.toString());
        return statements;
    }

    /**
     * @param part   the part of the page
     * @param values the value of each placeholder
     * @return the part as one script, each statement closed by a semicolon, for {@code psql -c}
     */
    public String script(final String part, final Map<String, String> values) {
        return String.join(";\n", statements(part, values)) + ";";
    }

    /**
     * Runs a part, retrying a statement that collides with another test JVM's catalog change.
     *
     * @param connection the connection that runs the part, a DBA's
     * @param part       the part of the page
     * @param values     the value of each placeholder
     * @throws SQLException if PostgreSQL refuses a statement; the statements before it stay applied
     */
    public void apply(final Connection connection, final String part, final Map<String, String> values)
            throws SQLException {
        Objects.requireNonNull(connection, "connection must not be null");
        DatabaseCollisions.execute(connection, statements(part, values).toArray(String[]::new));
    }

    private static String fill(final String block, final Map<String, String> values, final String part) {
        final Matcher matcher = PLACEHOLDER.matcher(block);
        final StringBuilder filled = new StringBuilder();
        while (matcher.find()) {
            final String value = values.get(matcher.group(1));
            if (value == null) {
                throw new IllegalArgumentException(
                        "The setup part '" + part + "' needs a value for the placeholder ${" + matcher.group(1) + "}.");
            }
            matcher.appendReplacement(filled, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(filled);
        return filled.toString();
    }
}
