package io.github.skyglass.ddc.composer.internal.adapter.processor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.util.Objects;

import javax.annotation.processing.Filer;
import javax.tools.FileObject;
import javax.tools.StandardLocation;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;

import io.github.skyglass.ddc.composer.application.port.MigrationWriter;

/**
 * Writes a migration under {@code db/migration/ddc/} into the classes the compiler produces, so it is part of the
 * application's jar, in a migration location of its own.
 */
@SecondaryAdapter
final class FilerMigrationWriter implements MigrationWriter {
    private final Filer filer;

    /** @param filer the compiler's file writer */
    FilerMigrationWriter(final Filer filer) {
        this.filer = Objects.requireNonNull(filer, "filer");
    }

    @Override
    public void write(final String fileName, final String sql) {
        try {
            final FileObject file = this.filer.createResource(StandardLocation.CLASS_OUTPUT, "",
                    LOCATION + "/" + fileName);
            try (Writer writer = file.openWriter()) {
                writer.write(sql);
            }
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
