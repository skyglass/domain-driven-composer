package net.skycomposer.sgc.testsupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FreshDatabaseSetupTest {
    private static final Pattern MARKER = Pattern.compile("<!-- fresh-database-setup:([a-z-]+) -->");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([A-Z_]+)}");

    // [utest -> dsn~dba-provides-identities~1]
    @Test
    void everyPartOfTheUserGuideFillsAllItsPlaceholders() throws IOException {
        final String page = Files.readString(RepositoryFiles.resolve(FreshDatabaseSetup.PAGE));
        final Map<String, String> values = new HashMap<>();
        final Matcher placeholder = PLACEHOLDER.matcher(page);
        while (placeholder.find()) {
            values.put(placeholder.group(1), "x_" + placeholder.group(1).toLowerCase(java.util.Locale.ROOT));
        }
        final Matcher marker = MARKER.matcher(page);
        int parts = 0;
        while (marker.find()) {
            final List<String> statements = FreshDatabaseSetup.guide().statements(marker.group(1), values);
            assertThat(statements).as(marker.group(1)).isNotEmpty()
                    .allSatisfy(statement -> assertThat(statement).doesNotContain("${").doesNotEndWith(";"));
            ++parts;
        }
        assertThat(parts).isGreaterThanOrEqualTo(10);
    }

    // [utest -> dsn~dba-provides-identities~1]
    @Test
    void keepsADollarQuotedBodyInOneStatement(@TempDir final Path folder) throws IOException {
        final FreshDatabaseSetup setup = FreshDatabaseSetup.of(Files.writeString(folder.resolve("page.md"), """
                <!-- fresh-database-setup:function -->
                ```sql
                CREATE FUNCTION f() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN
                  RETURN NEW;
                END
                $$;
                CREATE TRIGGER t BEFORE UPDATE ON ${TABLE} FOR EACH ROW EXECUTE FUNCTION f()
                ```
                """));
        assertThat(setup.statements("function", Map.of("TABLE", "account"))).containsExactly(
                "CREATE FUNCTION f() RETURNS trigger LANGUAGE plpgsql AS $$\nBEGIN\n  RETURN NEW;\nEND\n$$",
                "CREATE TRIGGER t BEFORE UPDATE ON account FOR EACH ROW EXECUTE FUNCTION f()");
    }

    // [utest -> dsn~dba-provides-identities~1]
    @Test
    void splitsAPartIntoItsStatementsWithTheirValues(@TempDir final Path folder) throws IOException {
        final FreshDatabaseSetup setup = FreshDatabaseSetup.of(Files.writeString(folder.resolve("page.md"), """
                <!-- fresh-database-setup:two -->
                ```sql
                CREATE ROLE ${ROLE} LOGIN;
                GRANT USAGE ON SCHEMA ${SCHEMA} TO ${ROLE}
                ```
                """));
        assertThat(setup.statements("two", Map.of("ROLE", "teller", "SCHEMA", "accounts")))
                .containsExactly("CREATE ROLE teller LOGIN", "GRANT USAGE ON SCHEMA accounts TO teller");
        assertThat(setup.script("two", Map.of("ROLE", "teller", "SCHEMA", "accounts")))
                .isEqualTo("CREATE ROLE teller LOGIN;\nGRANT USAGE ON SCHEMA accounts TO teller;");
    }

    // [utest -> dsn~dba-provides-identities~1]
    @Test
    void refusesAMissingPartABlocklessPartAndAMissingValue(@TempDir final Path folder) throws IOException {
        final FreshDatabaseSetup setup = FreshDatabaseSetup.of(Files.writeString(folder.resolve("page.md"), """
                <!-- fresh-database-setup:prose -->
                Only prose.
                <!-- fresh-database-setup:role -->
                ```sql
                CREATE ROLE ${ROLE}
                ```
                """));
        assertThatThrownBy(() -> setup.statements("missing", Map.of())).hasMessageContaining("no setup part 'missing'");
        assertThatThrownBy(() -> setup.statements("prose", Map.of())).hasMessageContaining("no sql block");
        assertThatThrownBy(() -> setup.statements("role", Map.of())).hasMessageContaining("${ROLE}");
        assertThatThrownBy(() -> FreshDatabaseSetup.of(folder.resolve("absent.md")))
                .hasMessageContaining("absent.md");
    }
}
