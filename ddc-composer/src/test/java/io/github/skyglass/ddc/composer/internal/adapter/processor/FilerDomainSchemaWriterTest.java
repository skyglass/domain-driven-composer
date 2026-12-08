package io.github.skyglass.ddc.composer.internal.adapter.processor;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Proxy;
import java.util.List;

import javax.annotation.processing.Filer;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.composer.domain.DomainSchema;

class FilerDomainSchemaWriterTest {
    @Test
    void reportsAFileTheCompilerCannotCreate() {
        final Filer failing = (Filer) Proxy.newProxyInstance(Filer.class.getClassLoader(), new Class<?>[] { Filer.class },
                (proxy, method, arguments) -> {
                    throw new IOException("the class output is read-only");
                });
        final FilerDomainSchemaWriter writer = new FilerDomainSchemaWriter(failing);
        final DomainSchema schema = new DomainSchema(List.of(), List.of());

        assertThatThrownBy(() -> writer.write(schema)).isInstanceOf(UncheckedIOException.class)
                .hasMessageContaining("read-only");
    }
}
