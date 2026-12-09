package io.github.skyglass.ddc.composer.application.port;

import org.jmolecules.architecture.hexagonal.SecondaryPort;

/** Writes a generated migration where the application's migration tool finds it. */
@SecondaryPort
public interface MigrationWriter {
    /** The migration location of the composer, apart from the application's own migrations. */
    String LOCATION = "db/migration/ddc";

    /**
     * @param fileName the migration's file name, such as {@code V1_1__ddc_account.sql}
     * @param sql      its statements
     */
    void write(String fileName, String sql);
}
