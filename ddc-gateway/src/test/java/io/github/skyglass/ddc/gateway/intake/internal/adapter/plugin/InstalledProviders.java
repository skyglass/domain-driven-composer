package io.github.skyglass.ddc.gateway.intake.internal.adapter.plugin;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import io.github.skyglass.ddc.database.spi.DatabaseProvider;
import io.github.skyglass.ddc.gateway.intake.application.port.ReferenceDatabases;
import io.github.skyglass.ddc.gateway.intake.application.service.DatabaseProviderFinderUseCase;
import io.github.skyglass.ddc.gateway.intake.domain.ReferenceDatabase;

/**
 * Providers installed beside a gateway instance as their own jars, each with its {@link java.util.ServiceLoader}
 * entry, the way an operator installs one, and the instance that starts with them.
 */
public final class InstalledProviders implements AutoCloseable {
    private static final String ENTRY = "META-INF/services/" + DatabaseProvider.class.getName();
    private final Path directory;
    private final List<URL> jars = new ArrayList<>();
    private URLClassLoader loader;

    /** @throws IOException when the directory of the jars cannot be made */
    public InstalledProviders() throws IOException {
        this.directory = Files.createTempDirectory("ddc-providers");
    }

    /** Installs the provider named {@code test} in a jar of its own. */
    public void installTheTestProvider() {
        install("test-provider.jar", TestDatabaseProvider.class);
    }

    /** Installs a second provider named {@code postgresql} in a jar of its own. */
    public void installASecondPostgresqlProvider() {
        install("second-postgresql-provider.jar", TestDatabaseProvider.SecondPostgresql.class,
                TestDatabaseProvider.class);
    }

    /** Installs a provider that fails while it is created, as one missing its configuration would. */
    public void installAFailingProvider() {
        install("failing-provider.jar", TestDatabaseProvider.Failing.class, TestDatabaseProvider.class);
    }

    /** Installs a jar whose entry names a provider class that it does not hold. */
    public void installABrokenProvider() {
        write("broken-provider.jar", "com.example.MissingDatabaseProvider", List.of());
    }

    /**
     * Starts the instance with the installed providers and the references.
     *
     * @param references the references' addresses by name
     * @return the instance's finder and its readiness
     */
    public Instance start(final Map<String, ReferenceDatabase> references) {
        this.loader = new JarsFirst(this.jars.toArray(URL[]::new), getClass().getClassLoader());
        final DatabaseProviderFinderUseCase finder = new DatabaseProviderFinderUseCase(
                new ServiceLoaderDatabaseProviders(this.loader), new ReferenceDatabases() {
                    @Override
                    public Optional<ReferenceDatabase> find(final String name) {
                        return Optional.ofNullable(references.get(name));
                    }

                    @Override
                    public List<ReferenceDatabase> all() {
                        return List.copyOf(references.values());
                    }
                });
        return new Instance(finder, new DatabaseProvidersHealthIndicator(finder).health().getDetails());
    }

    /**
     * A started instance.
     *
     * @param finder    its finder
     * @param readiness the details its readiness shows for its providers
     */
    public record Instance(DatabaseProviderFinderUseCase finder, Map<String, Object> readiness) {
    }

    @Override
    public void close() throws IOException {
        if (this.loader != null) {
            this.loader.close();
        }
        try (var files = Files.list(this.directory)) {
            for (final Path file : files.toList()) {
                Files.delete(file);
            }
        }
        Files.delete(this.directory);
    }

    /** Loads a class that a jar holds from the jar, as a gateway whose class path has only the jar would. */
    private static final class JarsFirst extends URLClassLoader {
        JarsFirst(final URL[] jars, final ClassLoader parent) {
            super(jars, parent);
        }

        @Override
        protected Class<?> loadClass(final String name, final boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                Class<?> type = findLoadedClass(name);
                if (type == null && findResource(name.replace('.', '/') + ".class") != null) {
                    type = findClass(name);
                }
                if (type == null) {
                    return super.loadClass(name, resolve);
                }
                if (resolve) {
                    resolveClass(type);
                }
                return type;
            }
        }
    }

    private void install(final String jar, final Class<? extends DatabaseProvider> provider,
            final Class<?>... alsoHeld) {
        final List<Class<?>> held = new ArrayList<>(List.of(alsoHeld));
        held.addFirst(provider);
        write(jar, provider.getName(), held);
    }

    private void write(final String jar, final String providerClass, final List<Class<?>> classFiles) {
        final Path file = this.directory.resolve(jar);
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(file))) {
            out.putNextEntry(new JarEntry(ENTRY));
            out.write((providerClass + "\n").getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            for (final Class<?> type : classFiles) {
                copyClass(out, type);
            }
            this.jars.add(file.toUri().toURL());
        } catch (final MalformedURLException exception) {
            throw new IllegalStateException(exception);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static void copyClass(final OutputStream jar, final Class<?> type) throws IOException {
        final String name = type.getName().replace('.', '/') + ".class";
        try (var bytes = type.getClassLoader().getResourceAsStream(name)) {
            ((JarOutputStream) jar).putNextEntry(new JarEntry(name));
            bytes.transferTo(jar);
            ((JarOutputStream) jar).closeEntry();
        }
    }
}
