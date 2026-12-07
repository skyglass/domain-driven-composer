package io.github.skyglass.ddc.testsupport;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Finds files of the repository from a test, whatever module the test runs in.
 */
public final class RepositoryFiles {

    private RepositoryFiles() {
    }

    /**
     * Returns the repository's root: the nearest directory, from the working directory upwards, that holds
     * {@code doc/system_requirements.md}.
     *
     * @return the root directory
     * @throws IllegalStateException if no such directory exists
     */
    public static Path root() {
        Path directory = Path.of("").toAbsolutePath();
        while (directory != null) {
            if (Files.isRegularFile(directory.resolve("doc/system_requirements.md"))) {
                return directory;
            }
            directory = directory.getParent();
        }
        throw new IllegalStateException("No repository root with doc/system_requirements.md above "
                + Path.of("").toAbsolutePath());
    }

    /**
     * Resolves a path relative to the repository's root.
     *
     * @param relativePath the path from the root, such as {@code doc/design/c4/context.md}
     * @return the absolute path
     */
    public static Path resolve(final String relativePath) {
        return root().resolve(relativePath);
    }
}
