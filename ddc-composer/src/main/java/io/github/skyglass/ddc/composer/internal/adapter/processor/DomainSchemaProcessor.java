package io.github.skyglass.ddc.composer.internal.adapter.processor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.annotation.processing.SupportedOptions;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.tools.Diagnostic;

import org.jmolecules.architecture.hexagonal.PrimaryAdapter;

import io.github.skyglass.ddc.composer.application.service.AggregateDeclaration;
import io.github.skyglass.ddc.composer.application.service.AggregateTableGeneratorUseCase;
import io.github.skyglass.ddc.composer.application.service.DomainSchemaCompilerUseCase;
import io.github.skyglass.ddc.composer.application.service.EventDeclaration;
import io.github.skyglass.ddc.composer.application.service.FieldDeclaration;
import io.github.skyglass.ddc.composer.domain.DomainRuleViolation;
import io.github.skyglass.ddc.database.spi.SqlDialect;
import io.github.skyglass.ddc.model.Aggregate;
import io.github.skyglass.ddc.model.AggregateId;
import io.github.skyglass.ddc.model.DomainEvent;
import io.github.skyglass.ddc.model.Field;

/**
 * The composer's annotation processor: reads the classes marked {@link Aggregate} and the records marked
 * {@link DomainEvent}, and once every round is over, compiles them into {@code META-INF/ddc/domain-schema.json}
 * (ADR-72) and generates the migration of every aggregate's tables in the dialect of the database plugin chosen with
 * {@code -Addc.database} (ADR-56). A refusal is a compiler error on the class or member it names, so the build fails and the IDE shows it in
 * place.
 */
@PrimaryAdapter
@SupportedAnnotationTypes({ "io.github.skyglass.ddc.model.Aggregate", "io.github.skyglass.ddc.model.DomainEvent" })
@SupportedOptions(DatabasePlugins.OPTION)
public final class DomainSchemaProcessor extends AbstractProcessor {
    private final List<AggregateDeclaration> aggregates = new ArrayList<>();
    private final List<EventDeclaration> events = new ArrayList<>();
    private final Map<String, Element> places = new HashMap<>();

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public boolean process(final Set<? extends TypeElement> annotations, final RoundEnvironment round) {
        for (final Element element : round.getElementsAnnotatedWith(Aggregate.class)) {
            this.aggregates.add(aggregate((TypeElement) element));
        }
        for (final Element element : round.getElementsAnnotatedWith(DomainEvent.class)) {
            this.events.add(event((TypeElement) element));
        }
        if (round.processingOver() && !(this.aggregates.isEmpty() && this.events.isEmpty())) {
            compile();
        }
        return false;
    }

    // [impl -> dsn~build-time-repository-generation~1]
    private void compile() {
        final SqlDialect dialect;
        try {
            dialect = DatabasePlugins.on(DomainSchemaProcessor.class.getClassLoader())
                    .chosen(this.processingEnv.getOptions().get(DatabasePlugins.OPTION));
        } catch (final DomainRuleViolation refusal) {
            this.processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, refusal.getMessage());
            return;
        }
        final FilerDomainSchemaWriter schemaWriter = new FilerDomainSchemaWriter(this.processingEnv.getFiler());
        final AggregateTableGeneratorUseCase tableGenerator = new AggregateTableGeneratorUseCase(dialect,
                new FilerMigrationWriter(this.processingEnv.getFiler()));
        final DomainSchemaCompilerUseCase compiler = new DomainSchemaCompilerUseCase(schema -> {
            schemaWriter.write(schema);
            tableGenerator.generate(schema);
        });
        for (final DomainRuleViolation refusal : compiler.compile(this.aggregates, this.events)) {
            this.processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, refusal.getMessage(),
                    this.places.get(refusal.location()));
        }
    }

    private AggregateDeclaration aggregate(final TypeElement type) {
        final String className = place(type);
        final List<FieldDeclaration> fields = new ArrayList<>();
        for (final Element member : type.getEnclosedElements()) {
            final boolean identity = member.getAnnotation(AggregateId.class) != null;
            final Field field = member.getAnnotation(Field.class);
            if (member.getKind() == ElementKind.FIELD && !member.getModifiers().contains(Modifier.STATIC)
                    && (identity || field != null)) {
                fields.add(field(className, member, field, identity));
            }
        }
        return new AggregateDeclaration(className, type.getAnnotation(Aggregate.class).value(), fields);
    }

    private EventDeclaration event(final TypeElement type) {
        final String className = place(type);
        final DomainEvent event = type.getAnnotation(DomainEvent.class);
        final List<FieldDeclaration> fields = type.getRecordComponents().stream()
                .map(component -> field(className, component, component.getAnnotation(Field.class), false)).toList();
        final String name = event.name().isBlank() ? className : event.name();
        return new EventDeclaration(className, name, event.version(), event.aggregate(), fields,
                Arrays.asList(event.channels()));
    }

    private FieldDeclaration field(final String className, final Element member, final Field field,
            final boolean identity) {
        final String name = member.getSimpleName().toString();
        this.places.put(className + "." + name, member);
        return new FieldDeclaration(name, javaType(member.asType()), field == null ? "" : field.type(), identity);
    }

    private String place(final TypeElement type) {
        final String className = type.getSimpleName().toString();
        this.places.put(className, type);
        return className;
    }

    private static String javaType(final TypeMirror type) {
        if (type.getKind().isPrimitive()) {
            return type.getKind().name().toLowerCase(java.util.Locale.ROOT);
        }
        if (type.getKind() == TypeKind.DECLARED) {
            return ((TypeElement) ((DeclaredType) type).asElement()).getQualifiedName().toString();
        }
        return type.toString();
    }
}
