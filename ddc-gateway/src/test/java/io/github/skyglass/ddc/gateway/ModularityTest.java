package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

/**
 * Verifies the boundaries of the Spring Modulith application modules (ADR-4) and keeps their committed views in
 * {@code doc/design/modules/} the same as the code.
 */
class ModularityTest {
    private static final ApplicationModules MODULES = ApplicationModules.of(GatewayApplication.class);
    static final Path COMMITTED_VIEWS = Path.of("..", "doc", "design", "modules");
    private static final Path GENERATED_VIEWS = Path.of("target", "spring-modulith-docs");

    // [utest -> dsn~spring-modulith-application-modules~1]
    @Test
    void modulesRespectTheirBoundaries() {
        MODULES.verify();
    }

    /**
     * The component view, one view per module, and the module canvases. A difference writes the generated views over
     * the committed ones and fails, so the next build passes once they are committed.
     */
    // [utest -> dsn~spring-modulith-application-modules~1]
    @Test
    void committedModuleViewsMatchTheModules() throws IOException {
        new Documenter(MODULES, Documenter.Options.defaults().withOutputFolder(GENERATED_VIEWS.toString()))
                .writeModulesAsPlantUml()
                .writeIndividualModulesAsPlantUml()
                .writeModuleCanvases();
        final Map<String, String> generated = read(GENERATED_VIEWS);
        final Map<String, String> committed = read(COMMITTED_VIEWS);
        if (!generated.equals(committed)) {
            write(COMMITTED_VIEWS, generated);
        }
        assertThat(committed).as("The module views changed; the new views are written to %s, commit them",
                COMMITTED_VIEWS).isEqualTo(generated);
    }

    /** @return each file's name and its content, with the lines of every relationship sorted */
    static Map<String, String> read(final Path folder) throws IOException {
        final Map<String, String> files = new TreeMap<>();
        if (!Files.isDirectory(folder)) {
            return files;
        }
        try (Stream<Path> paths = Files.list(folder)) {
            paths.filter(Files::isRegularFile).forEach(path -> files.put(path.getFileName().toString(),
                    normalized(readFile(path))));
        }
        return files;
    }

    /** Sorts each block of relationship lines ({@code a --> b}), whose order the Documenter does not keep stable. */
    static String normalized(final String content) {
        final List<String> lines = content.lines().toList();
        final StringBuilder result = new StringBuilder();
        int index = 0;
        while (index < lines.size()) {
            if (isRelationship(lines.get(index))) {
                final int start = index;
                while (index < lines.size() && isRelationship(lines.get(index))) {
                    index++;
                }
                lines.subList(start, index).stream().sorted().forEach(line -> result.append(line).append('\n'));
            } else {
                result.append(lines.get(index)).append('\n');
                index++;
            }
        }
        return result.toString();
    }

    private static boolean isRelationship(final String line) {
        return line.contains("-->") || line.contains("..>") || line.startsWith("Rel(") || line.startsWith("Rel_");
    }

    private static String readFile(final Path path) {
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static void write(final Path folder, final Map<String, String> files) throws IOException {
        Files.createDirectories(folder);
        try (Stream<Path> paths = Files.list(folder)) {
            for (final Path stale : paths.filter(path -> !files.containsKey(path.getFileName().toString())).toList()) {
                Files.delete(stale);
            }
        }
        for (final Map.Entry<String, String> file : files.entrySet()) {
            Files.writeString(folder.resolve(file.getKey()), file.getValue(), StandardCharsets.UTF_8);
        }
    }
}
