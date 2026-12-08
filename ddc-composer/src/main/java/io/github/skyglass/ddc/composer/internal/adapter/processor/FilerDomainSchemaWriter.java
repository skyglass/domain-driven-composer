package io.github.skyglass.ddc.composer.internal.adapter.processor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import javax.annotation.processing.Filer;
import javax.tools.FileObject;
import javax.tools.StandardLocation;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;

import io.github.skyglass.ddc.composer.application.port.DomainSchemaWriter;
import io.github.skyglass.ddc.composer.domain.AggregateDescriptor;
import io.github.skyglass.ddc.composer.domain.DomainSchema;
import io.github.skyglass.ddc.composer.domain.EventDescriptor;
import io.github.skyglass.ddc.composer.domain.FieldDescriptor;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Writes the domain schema as {@code META-INF/ddc/domain-schema.json} into the classes the compiler produces, so it is
 * part of the application's jar (ADR-72).
 */
@SecondaryAdapter
final class FilerDomainSchemaWriter implements DomainSchemaWriter {
    /** Where the schema is written, relative to the class output. */
    static final String LOCATION = "META-INF/ddc/domain-schema.json";

    private static final JsonMapper JSON = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    private final Filer filer;

    /** @param filer the compiler's file writer */
    FilerDomainSchemaWriter(final Filer filer) {
        this.filer = Objects.requireNonNull(filer, "filer");
    }

    @Override
    public void write(final DomainSchema schema) {
        try {
            final FileObject file = this.filer.createResource(StandardLocation.CLASS_OUTPUT, "", LOCATION);
            try (Writer writer = file.openWriter()) {
                writer.write(json(schema));
            }
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /**
     * @param schema the domain schema
     * @return its JSON document, ending with a line break
     */
    // [impl -> dsn~build-time-repository-generation~1]
    static String json(final DomainSchema schema) {
        final ObjectNode document = JSON.createObjectNode();
        final ArrayNode aggregates = document.putArray("aggregates");
        for (final AggregateDescriptor aggregate : schema.aggregates()) {
            final ObjectNode node = aggregates.addObject().put("name", aggregate.name());
            field(node.putObject("identity"), aggregate.identity());
            fields(node.putArray("fields"), aggregate);
        }
        final ArrayNode events = document.putArray("events");
        for (final EventDescriptor event : schema.events()) {
            final ObjectNode node = events.addObject().put("name", event.name()).put("version", event.version())
                    .put("aggregate", event.aggregate());
            final ArrayNode fields = node.putArray("fields");
            event.fields().forEach(field -> field(fields.addObject(), field));
            event.channels().forEach(node.putArray("channels")::add);
        }
        schema.channels().forEach(document.putArray("channels")::add);
        return new String(JSON.writeValueAsBytes(document), StandardCharsets.UTF_8) + "\n";
    }

    private static void fields(final ArrayNode array, final AggregateDescriptor aggregate) {
        aggregate.fields().forEach(field -> field(array.addObject(), field));
    }

    private static void field(final ObjectNode node, final FieldDescriptor field) {
        node.put("name", field.name()).put("type", field.type().toString());
    }
}
