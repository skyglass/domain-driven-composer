package io.github.skyglass.ddc.testsupport;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

import org.testcontainers.DockerClientFactory;
import org.testcontainers.images.builder.ImageFromDockerfile;

/**
 * PostgreSQL 18 with the validator module of token logins (ADR-164), built from {@code postgresql-openid/Dockerfile}
 * once per machine and tagged by the Dockerfile's hash, so that later runs and other test JVMs reuse it, and a changed
 * Dockerfile builds a new one ({@code probe-postgresqls-openid-login}).
 */
public final class PostgresqlOpenidImage {
    /** The repository of the image's tags. */
    public static final String REPOSITORY = "ddc-test-postgresql-openid";
    private static final String DOCKERFILE = "postgresql-openid/Dockerfile";

    private PostgresqlOpenidImage() {
    }

    /** @return the image's name, built first when the machine does not have it yet */
    public static String name() {
        final String name = nameOf(dockerfile());
        BuildLock.whileHolding(Path.of(System.getProperty("java.io.tmpdir"), "ddc-test-postgresql-openid.lock"), () -> {
            if (!exists(name)) {
                new ImageFromDockerfile(name, false).withFileFromClasspath("Dockerfile",
                        "io/github/skyglass/ddc/testsupport/" + DOCKERFILE).get();
            }
        });
        return name;
    }

    /**
     * @param dockerfile the Dockerfile's content
     * @return the image's name, tagged by the content's hash
     */
    static String nameOf(final byte[] dockerfile) {
        try {
            return REPOSITORY + ":" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(dockerfile))
                    .substring(0, 16);
        } catch (final GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }

    static byte[] dockerfile() {
        try (InputStream input = PostgresqlOpenidImage.class.getResourceAsStream(DOCKERFILE)) {
            if (input == null) {
                throw new IllegalStateException("The test support has no " + DOCKERFILE + ".");
            }
            return input.readAllBytes();
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static boolean exists(final String name) {
        return !DockerClientFactory.instance().client().listImagesCmd().withReferenceFilter(name).exec().isEmpty();
    }
}
