package io.github.skyglass.ddc.jdbc;

import java.time.ZoneId;

/**
 * The time zone of the application that uses the driver, in which a time with a time zone reads as text, as on
 * PostgreSQL's driver, which tells the database to use the application's zone; JDBC's own {@code Timestamp} and
 * {@code Time} work in it too. The one place of the driver that reads the JVM's default zone (ADR-135).
 */
final class ApplicationZone {
    private ApplicationZone() {
    }

    /** @return the application's time zone */
    static ZoneId zone() {
        return ZoneId.systemDefault();
    }
}
