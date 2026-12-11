package io.github.skyglass.ddc.jdbc;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Driver;
import java.util.List;
import java.util.ServiceLoader;
import java.util.jar.JarFile;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * The self-contained jar, as a JDBC tool loads it: alone, in a class loader that sees only the JDK, with Jackson and
 * the error codes moved into the driver's own package, so that it never meets the tool's own copies (ADR-153).
 */
class SelfContainedJarIT {
    // [itest -> dsn~jdbc-driver-over-the-gateway-protocol~1]
    @Test
    void loadsAloneInAFreshClassLoaderWithJacksonInsideTheDriversPackage() throws Exception {
        final Path jar = selfContainedJar();
        try (JarFile entries = new JarFile(jar.toFile())) {
            final List<String> classes = entries.stream().map(java.util.jar.JarEntry::getName)
                    .filter(name -> name.endsWith(".class")).toList();
            assertThat(classes).allMatch(name -> name.startsWith("io/github/skyglass/ddc/jdbc/"))
                    .anyMatch(name -> name.startsWith("io/github/skyglass/ddc/jdbc/shaded/jackson/"))
                    .anyMatch(name -> name.startsWith("io/github/skyglass/ddc/jdbc/shaded/errors/"));
        }
        try (URLClassLoader alone = new URLClassLoader(new URL[] { jar.toUri().toURL() },
                ClassLoader.getPlatformClassLoader())) {
            final List<Driver> drivers = ServiceLoader.load(Driver.class, alone).stream()
                    .map(ServiceLoader.Provider::get).filter(driver -> driver.getClass().getClassLoader() == alone)
                    .toList();
            assertThat(drivers).singleElement().satisfies(driver -> {
                assertThat(driver.getClass().getName()).isEqualTo("io.github.skyglass.ddc.jdbc.DdcDriver");
                assertThat(driver.acceptsURL("jdbc:ddc://gateway.bank.example/rewind-bank")).isTrue();
                assertThat(driver.acceptsURL("jdbc:postgresql://gateway.bank.example/rewind-bank")).isFalse();
            });
            final Class<?> json = Class.forName("io.github.skyglass.ddc.jdbc.Json", true, alone);
            final java.lang.reflect.Field mapper = json.getDeclaredField("MAPPER");
            mapper.setAccessible(true);
            assertThat(mapper.get(null).getClass().getName())
                    .startsWith("io.github.skyglass.ddc.jdbc.shaded.jackson.");
        }
    }

    private static Path selfContainedJar() throws IOException {
        try (Stream<Path> built = Files.list(Path.of("target"))) {
            return built.filter(path -> path.getFileName().toString().matches("ddc-jdbc-.*-all\\.jar")).findFirst()
                    .orElseThrow(() -> new AssertionError("The build made no self-contained jar in target."));
        }
    }
}
