package io.github.skyglass.ddc.gateway.architecture;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Finds SQL in the string literals and text blocks of Java sources: a rule about what SQL a class may send reads its
 * literals, since class files keep no trace of a constant's text in a form ArchUnit checks.
 */
final class SqlLiterals {
    /** A statement that creates, changes, or drops a role or a user, grants, or revokes. */
    static final Pattern ROLES_AND_GRANTS = Pattern.compile(
            "(?i)\\b(CREATE|ALTER)\\s+(ROLE|USER)\\b|\\bGRANT\\s+\\w+(\\s*,\\s*\\w+)*\\s+(ON|TO)\\b|\\bREVOKE\\s+\\w+");
    /** A statement that changes the server's configuration. */
    static final Pattern ALTER_SYSTEM = Pattern.compile("(?i)\\bALTER\\s+SYSTEM\\b");
    /** A statement that creates a schema. */
    static final Pattern CREATE_SCHEMA = Pattern.compile("(?i)\\bCREATE\\s+SCHEMA\\b");
    private static final Pattern LITERAL = Pattern.compile("\"\"\"(.*?)\"\"\"|\"((?:[^\"\\\\\\n]|\\\\.)*)\"",
            Pattern.DOTALL);

    private SqlLiterals() {
    }

    /**
     * @param roots   the source folders to read
     * @param pattern the SQL to find
     * @param allowed the file names that may hold it, each with its reason where the caller states it
     * @return each Java file under the roots, not allowed, that holds the SQL in a literal, relative to its root
     */
    static List<String> findings(final List<Path> roots, final Pattern pattern, final Set<String> allowed) {
        return roots.stream().filter(Files::isDirectory).flatMap(root -> javaFiles(root)
                .filter(file -> !allowed.contains(file.getFileName().toString()))
                .filter(file -> holds(file, pattern)).map(file -> root.relativize(file).toString())).sorted()
                .toList();
    }

    /**
     * @param folder a folder of the repository, such as a module
     * @param kind   {@code main} or {@code test}
     * @return the Java source folders of every module under the folder
     */
    static List<Path> sourceRoots(final Path folder, final String kind) {
        try (Stream<Path> modules = Files.list(folder)) {
            return modules.map(module -> module.resolve("src").resolve(kind).resolve("java")).filter(Files::isDirectory)
                    .sorted().toList();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static Stream<Path> javaFiles(final Path root) {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(file -> file.toString().endsWith(".java")).toList().stream();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static boolean holds(final Path file, final Pattern pattern) {
        try {
            final Matcher literal = LITERAL.matcher(Files.readString(file));
            while (literal.find()) {
                final String text = literal.group(1) != null ? literal.group(1) : literal.group(2);
                if (pattern.matcher(text).find()) {
                    return true;
                }
            }
            return false;
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
