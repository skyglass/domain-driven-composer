package io.github.skyglass.ddc.composer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;

import io.github.skyglass.ddc.composer.internal.adapter.processor.DomainSchemaProcessor;

/**
 * Compiles Java sources in memory with the composer's annotation processor, as a developer's build does, and keeps the
 * compiler's errors and the domain schema it wrote.
 *
 * @param succeeded whether the compilation succeeded
 * @param errors    the compiler's error messages, each with the element's name before it
 * @param schema     the written {@code META-INF/ddc/domain-schema.json}, if any
 * @param migrations the written migrations of {@code db/migration/ddc/}, by file name, sorted
 */
public record ProcessorCompilation(boolean succeeded, List<String> errors, Optional<String> schema,
        Map<String, String> migrations) {
    private static final String SCHEMA = "META-INF/ddc/domain-schema.json";

    /**
     * Compiles with the PostgreSQL plugin chosen, as a developer's build does.
     *
     * @param sources the sources by their simple class name, all in the package {@code fixture}
     * @return the result of the compilation
     */
    public static ProcessorCompilation compile(final Map<String, String> sources) {
        return compile(sources, Optional.of("postgresql"));
    }

    /**
     * @param sources  the sources by their simple class name, all in the package {@code fixture}
     * @param database the database plugin chosen with {@code -Addc.database}, or empty for none
     * @return the result of the compilation
     */
    public static ProcessorCompilation compile(final Map<String, String> sources, final Optional<String> database) {
        final JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        final DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager files = compiler.getStandardFileManager(diagnostics, Locale.ROOT, null)) {
            final Path output = Files.createTempDirectory("ddc-composer-");
            try {
                files.setLocationFromPaths(StandardLocation.CLASS_OUTPUT, List.of(output));
                final List<JavaFileObject> units = new ArrayList<>();
                sources.forEach((name, text) -> units.add(new Source(name, text)));
                final List<String> options = new ArrayList<>(
                        List.of("-classpath", System.getProperty("java.class.path"), "-proc:only"));
                database.ifPresent(name -> options.add("-Addc.database=" + name));
                final JavaCompiler.CompilationTask task = compiler.getTask(null, files, diagnostics, options, null,
                        units);
                task.setProcessors(List.of(new DomainSchemaProcessor()));
                final boolean succeeded = task.call();
                final List<String> errors = diagnostics.getDiagnostics().stream()
                        .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR)
                        .map(diagnostic -> diagnostic.getMessage(Locale.ROOT)).toList();
                final Path schema = output.resolve(SCHEMA);
                return new ProcessorCompilation(succeeded, errors,
                        Files.exists(schema) ? Optional.of(Files.readString(schema)) : Optional.empty(),
                        migrations(output.resolve("db/migration/ddc")));
            } finally {
                delete(output);
            }
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static Map<String, String> migrations(final Path folder) throws IOException {
        final Map<String, String> migrations = new java.util.TreeMap<>();
        if (Files.isDirectory(folder)) {
            try (var paths = Files.list(folder)) {
                for (final Path path : paths.toList()) {
                    migrations.put(path.getFileName().toString(), Files.readString(path));
                }
            }
        }
        return java.util.Collections.unmodifiableMap(migrations);
    }

    private static void delete(final Path folder) throws IOException {
        try (var paths = Files.walk(folder)) {
            for (final Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.delete(path);
            }
        }
    }

    private static final class Source extends SimpleJavaFileObject {
        private final String text;

        Source(final String name, final String text) {
            super(URI.create("string:///fixture/" + name + Kind.SOURCE.extension), Kind.SOURCE);
            this.text = text;
        }

        @Override
        public CharSequence getCharContent(final boolean ignoreEncodingErrors) {
            return this.text;
        }
    }
}
