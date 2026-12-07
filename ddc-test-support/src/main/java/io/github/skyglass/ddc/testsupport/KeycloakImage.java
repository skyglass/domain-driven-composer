package io.github.skyglass.ddc.testsupport;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Keycloak image that {@code config/keycloak/compose.yml} pins, for the demo and the tests alike. Reading it starts
 * nothing, unlike touching {@link KeycloakFixture}, which starts the shared Keycloak.
 */
public final class KeycloakImage {
    private static final Pattern IMAGE = Pattern.compile("image: (\\S+)");

    private KeycloakImage() {
    }

    /** @return the image that {@code config/keycloak/compose.yml} names */
    public static String name() {
        return name(KeycloakFixture.CONFIG.resolve("compose.yml"));
    }

    static String name(final Path compose) {
        try {
            final Matcher matcher = IMAGE.matcher(Files.readString(compose));
            if (!matcher.find()) {
                throw new IllegalStateException(compose + " names no Keycloak image.");
            }
            return matcher.group(1);
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
