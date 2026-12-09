package io.github.skyglass.ddc.composer.internal.adapter.processor;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Proxy;

import javax.annotation.processing.Filer;

import org.junit.jupiter.api.Test;

class FilerMigrationWriterTest {
    @Test
    void reportsAFileTheCompilerCannotCreate() {
        final Filer failing = (Filer) Proxy.newProxyInstance(Filer.class.getClassLoader(), new Class<?>[] { Filer.class },
                (proxy, method, arguments) -> {
                    throw new IOException("the class output is read-only");
                });
        final FilerMigrationWriter writer = new FilerMigrationWriter(failing);

        assertThatThrownBy(() -> writer.write("V1_1__ddc_account.sql", "SELECT 1;"))
                .isInstanceOf(UncheckedIOException.class).hasMessageContaining("read-only");
    }
}
