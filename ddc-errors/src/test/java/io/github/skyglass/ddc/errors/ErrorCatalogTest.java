package io.github.skyglass.ddc.errors;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Every error code in the product's sources is registered (ADR-48): its prefix is the one {@code error_code_config.yml}
 * gives the package it is used in, no code is used twice, and no code is above its module's highest index, which is
 * the highest one used.
 */
class ErrorCatalogTest {
    private static final Path ROOT = Path.of("..");
    private static final Pattern CODE = Pattern.compile("\"([EWF])-([A-Z]+)-([0-9]+)\"");
    private static final Pattern PACKAGE = Pattern.compile("(?m)^package ([\\w.]+);");
    private static final Pattern TAG = Pattern.compile(
            "(?m)^  ([A-Z]+):[ \\t]*\\n[ \\t]+packages: \\[([^]\\n]*)][ \\t]*\\n[ \\t]+highest-index: (\\d+)");

    /** A module's prefix in the catalog. */
    record Tag(String prefix, List<String> packages, int highestIndex) {
    }

    /** One use of a code in a source file. */
    record Use(String code, String prefix, int index, String javaPackage, Path file) {
    }

    // [utest -> dsn~error-codes-with-mitigations~1]
    @Test
    void everyCodeIsRegisteredOnceForTheModuleThatUsesIt() {
        assertThat(problems(catalog(read(ROOT.resolve("error_code_config.yml"))), uses(sources()))).isEmpty();
    }

    // [utest -> dsn~error-codes-with-mitigations~1]
    @Test
    void reportsADuplicateAnUnregisteredAndAMisplacedCode() {
        final List<Tag> tags = List.of(new Tag("DDC", List.of("io.github.skyglass.ddc.gateway"), 1),
                new Tag("ERR", List.of("io.github.skyglass.ddc.errors"), 0),
                new Tag("PG", List.of("io.github.skyglass.ddc.database.postgresql"), 2));
        final List<Use> uses = List.of(use("E-DDC-1", "io.github.skyglass.ddc.gateway"),
                use("W-DDC-1", "io.github.skyglass.ddc.gateway.access"), use("E-XY-1", "io.github.skyglass.ddc.gateway"),
                use("E-ERR-1", "io.github.skyglass.ddc.gateway"), use("E-DDC-2", "io.github.skyglass.ddc.gateway"));
        assertThat(problems(tags, uses)).containsExactly(
                "DDC-1 is used twice: A.java and A.java",
                "E-XY-1 in A.java has no prefix XY in error_code_config.yml",
                "E-ERR-1 in A.java belongs to DDC, the prefix of io.github.skyglass.ddc.gateway",
                "E-DDC-2 in A.java is above the highest index 1 of DDC",
                "PG has the highest index 2, but uses only 0");
    }

    static List<String> problems(final List<Tag> tags, final List<Use> uses) {
        final List<String> problems = new ArrayList<>();
        final Map<String, Use> seen = new TreeMap<>();
        final Map<String, Integer> highest = new TreeMap<>();
        for (final Use use : uses) {
            final String key = use.prefix() + "-" + use.index();
            final Use earlier = seen.putIfAbsent(key, use);
            if (earlier != null) {
                problems.add(key + " is used twice: " + earlier.file().getFileName() + " and " + use.file().getFileName());
            }
            final Tag owner = owner(tags, use.javaPackage());
            if (tags.stream().noneMatch(tag -> tag.prefix().equals(use.prefix()))) {
                problems.add(use.code() + " in " + use.file().getFileName() + " has no prefix " + use.prefix()
                        + " in error_code_config.yml");
            } else if (owner == null || !owner.prefix().equals(use.prefix())) {
                problems.add(use.code() + " in " + use.file().getFileName() + " belongs to "
                        + (owner == null ? "no prefix" : owner.prefix()) + ", the prefix of " + use.javaPackage());
            } else if (use.index() > owner.highestIndex()) {
                problems.add(use.code() + " in " + use.file().getFileName() + " is above the highest index "
                        + owner.highestIndex() + " of " + owner.prefix());
            }
            highest.merge(use.prefix(), use.index(), Math::max);
        }
        for (final Tag tag : tags) {
            final int used = highest.getOrDefault(tag.prefix(), 0);
            if (used < tag.highestIndex()) {
                problems.add(tag.prefix() + " has the highest index " + tag.highestIndex() + ", but uses only " + used);
            }
        }
        return problems;
    }

    private static Tag owner(final List<Tag> tags, final String javaPackage) {
        return tags.stream()
                .flatMap(tag -> tag.packages().stream()
                        .filter(owned -> javaPackage.equals(owned) || javaPackage.startsWith(owned + "."))
                        .map(owned -> Map.entry(owned, tag)))
                .max(Comparator.comparingInt(entry -> entry.getKey().length())).map(Map.Entry::getValue).orElse(null);
    }

    static List<Tag> catalog(final String text) {
        final List<Tag> tags = new ArrayList<>();
        final Matcher tag = TAG.matcher(text);
        while (tag.find()) {
            tags.add(new Tag(tag.group(1),
                    Stream.of(tag.group(2).split(",")).map(String::strip).filter(name -> !name.isEmpty()).toList(),
                    Integer.parseInt(tag.group(3))));
        }
        return tags;
    }

    private static List<Use> uses(final List<Path> files) {
        final List<Use> uses = new ArrayList<>();
        for (final Path file : files) {
            final String source = read(file);
            final Matcher javaPackage = PACKAGE.matcher(source);
            final String name = javaPackage.find() ? javaPackage.group(1) : "";
            final Matcher code = CODE.matcher(source);
            while (code.find()) {
                uses.add(new Use(code.group(1) + "-" + code.group(2) + "-" + code.group(3), code.group(2),
                        Integer.parseInt(code.group(3)), name, file));
            }
        }
        return uses;
    }

    private static List<Path> sources() {
        try (Stream<Path> modules = Files.list(ROOT)) {
            return modules.filter(module -> module.getFileName().toString().startsWith("ddc-"))
                    .map(module -> module.resolve("src/main/java")).filter(Files::isDirectory)
                    .flatMap(ErrorCatalogTest::javaFiles).sorted().toList();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static Stream<Path> javaFiles(final Path directory) {
        try (Stream<Path> files = Files.walk(directory)) {
            return files.filter(file -> file.toString().endsWith(".java")).toList().stream();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static String read(final Path file) {
        try {
            return Files.readString(file);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static Use use(final String code, final String javaPackage) {
        final String[] parts = code.split("-");
        return new Use(code, parts[1], Integer.parseInt(parts[2]), javaPackage, Path.of("A.java"));
    }
}
