package net.skycomposer.sgc.gateway.bdd.writeintake.choosesynchronousorasynchronouswritesineveryclient.writemodedispatcher;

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
 * The user-guide page "Write synchronously or asynchronously" shows exactly the code that the scenarios of
 * {@code write-mode-dispatcher} run: each example as a whole, and each "after" configuration of its migration section
 * as a part of an example, so the page cannot drift from what works.
 */
class WriteModesGuidePageTest {
    private static final Path PAGE = Path.of("../doc/user-guide/write-synchronously-or-asynchronously.md");
    private static final Path SOURCES = Path.of("src/test/java/net/skycomposer/sgc/gateway/bdd/writeintake/"
            + "choosesynchronousorasynchronouswritesineveryclient/writemodedispatcher");
    private static final Path RESOURCES = Path.of(
            "src/test/resources/net/skycomposer/sgc/gateway/bdd/writeintake/writemodedispatcher");

    @Test
    void showsTheExamplesThatTheScenarioRuns() throws IOException {
        final String page = Files.readString(PAGE);
        assertThat(blocks(page, "java").getFirst()).isEqualTo(java("WriteModesExample.java"));
        assertThat(blocks(page, "java").get(1)).isEqualTo(java("ProducerResendExample.java"));
        assertThat(blocks(page, "python").getFirst()).isEqualTo(Files.readString(RESOURCES.resolve("write_modes.py"))
                .strip());
        assertThat(blocks(page, "go").getFirst()).isEqualTo(Files.readString(RESOURCES.resolve("write_modes.go"))
                .strip());
    }

    @Test
    void migratesToConfigurationsThatTheScenariosRun() throws IOException {
        final String page = Files.readString(PAGE);
        assertThat(blocks(page, "java")).hasSize(3);
        assertThat(lines(java("SgcJdbcPoolExample.java"))).containsSubsequence(lines(blocks(page, "java").get(2)));
        assertThat(lines(Files.readString(RESOURCES.resolve("write_modes.py"))))
                .containsSubsequence(lines(blocks(page, "python").get(1)));
        assertThat(lines(Files.readString(RESOURCES.resolve("write_modes.go"))))
                .containsSubsequence(lines(blocks(page, "go").get(1)));
    }

    private static String java(final String name) throws IOException {
        return Files.readString(SOURCES.resolve(name)).replaceFirst("(?s)^package [^\\n]+\\n\\n", "").strip();
    }

    private static List<String> lines(final String code) {
        return code.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
    }

    private static List<String> blocks(final String page, final String language) {
        final Matcher block = Pattern.compile("(?s)```" + language + "\\n(.*?)\\n```").matcher(page);
        final List<String> found = new ArrayList<>();
        while (block.find()) {
            found.add(block.group(1).strip());
        }
        assertThat(found).as("the page's %s examples", language).isNotEmpty();
        return found;
    }
}
