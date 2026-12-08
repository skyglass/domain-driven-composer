package io.github.skyglass.ddc.gateway.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * Every general decision is a record a reader and the trace can rely on (ADR-166): each ADR and constraint has a
 * stable OpenFastTrace ID and a status, and once it is {@code draft} it names the evidence it needs. The rules of how
 * the items trace are {@code TraceRulesArchitectureTest}.
 */
class DesignRecordsArchitectureTest {
    private static final Path DESIGN = Path.of("..", "doc", "design");
    private static final Pattern HEADING = Pattern.compile("(?m)^#{3,4} (.+)$");
    private static final Pattern ID = Pattern.compile("\\A\\s*`(dsn|constr)~[a-z0-9-]+~\\d+`");
    private static final Pattern STATUS = Pattern.compile("(?m)^Status: (proposed|draft|approved|superseded by .+)$");
    private static final Pattern NEEDS = Pattern.compile("(?m)^Needs: \\S");

    // [utest -> dsn~every-decision-and-threat-traces-upward~1]
    @Test
    void everyDecisionAndConstraintHasAnIdAStatusAndItsNeedsOnceDraft() throws IOException {
        final List<String> problems = new ArrayList<>();
        problems.addAll(problems(Files.readString(DESIGN.resolve("architecture_decisions.md")), "#### ADR-"));
        problems.addAll(problems(Files.readString(DESIGN.resolve("constraints.md")), "### "));
        assertThat(problems).as("dsn~every-decision-and-threat-traces-upward~1").isEmpty();
    }

    // [utest -> dsn~every-decision-and-threat-traces-upward~1]
    @Test
    void reportsAMissingIdAMissingStatusAndADraftWithoutNeeds() {
        final String records = """
                #### ADR-1: Without an ID

                Status: proposed

                #### ADR-2: Without a status
                `dsn~without-status~1`

                #### ADR-3: A draft without needs
                `dsn~draft-without-needs~1`

                Status: draft

                #### ADR-4: Complete
                `dsn~complete~1`

                Status: draft

                Needs: utest
                """;
        assertThat(problems(records, "#### ADR-")).containsExactly("ADR-1: Without an ID has no stable ID",
                "ADR-2: Without a status has no status", "ADR-3: A draft without needs is draft without Needs");
    }

    /** @return a problem for every record, a heading starting with the prefix, that lacks an ID, a status, or Needs */
    static List<String> problems(final String document, final String prefix) {
        final List<String> problems = new ArrayList<>();
        final Matcher headings = HEADING.matcher(document);
        final List<int[]> spans = new ArrayList<>();
        while (headings.find()) {
            spans.add(new int[] { headings.start(), headings.end() });
        }
        for (int index = 0; index < spans.size(); ++index) {
            final String heading = document.substring(spans.get(index)[0], spans.get(index)[1]);
            if (!heading.startsWith(prefix)) {
                continue;
            }
            final int end = index + 1 < spans.size() ? spans.get(index + 1)[0] : document.length();
            final String body = document.substring(spans.get(index)[1], end);
            final String name = heading.replaceFirst("^#+ ", "");
            final Matcher status = STATUS.matcher(body);
            if (!ID.matcher(body).lookingAt()) {
                problems.add(name + " has no stable ID");
            } else if (!status.find()) {
                problems.add(name + " has no status");
            } else if ("draft".equals(status.group(1)) && !NEEDS.matcher(body).find()) {
                problems.add(name + " is draft without Needs");
            }
        }
        return problems;
    }
}
