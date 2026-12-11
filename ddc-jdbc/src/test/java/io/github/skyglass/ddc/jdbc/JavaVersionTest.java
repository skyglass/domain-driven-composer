package io.github.skyglass.ddc.jdbc;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/** The driver runs on Java 17, so that applications on older Java versions than the gateway's can use it. */
class JavaVersionTest {
    private static final int JAVA_17 = 61;

    // [utest -> dsn~jdbc-driver-over-the-gateway-protocol~1]
    @Test
    void buildsEveryClassOfTheDriverForJava17() throws IOException {
        final Path classes = Path.of(DdcDriver.class.getProtectionDomain().getCodeSource().getLocation().getPath());
        final List<Path> files;
        try (Stream<Path> walk = Files.walk(classes)) {
            files = walk.filter(file -> file.toString().endsWith(".class")).toList();
        }
        assertThat(files).hasSizeGreaterThan(20);
        for (final Path file : files) {
            assertThat(majorVersion(file)).as(file.toString()).isLessThanOrEqualTo(JAVA_17);
        }
    }

    private static int majorVersion(final Path file) throws IOException {
        try (InputStream input = Files.newInputStream(file); DataInputStream data = new DataInputStream(input)) {
            data.readInt();
            data.readUnsignedShort();
            return data.readUnsignedShort();
        }
    }
}
