package io.github.skyglass.ddc.composer.bdd.composition.describeaggregateswithannotations.domainschemacompiler;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import io.github.skyglass.ddc.composer.ProcessorCompilation;

/**
 * The state of a {@code domain-schema-compiler} scenario: the annotated sources the developer wrote, and the result of
 * building them.
 */
final class DomainSchemaCompilerUseCaseFixture {
    private static final String SOURCE = """
            package fixture;

            import io.github.skyglass.ddc.model.*;

            %s
            """;

    private final Map<String, String> sources = new LinkedHashMap<>();
    private ProcessorCompilation compilation;

    void aggregate(final String className, final String name, final String members) {
        this.sources.put(className, SOURCE.formatted("@Aggregate(\"" + name + "\")\nclass " + className + " {\n"
                + members + "}\n"));
    }

    void event(final String className, final String name, final int version, final String aggregate,
            final String channel) {
        this.sources.put(className, SOURCE.formatted("@DomainEvent(name = \"" + name + "\", version = " + version
                + ", aggregate = \"" + aggregate + "\", channels = \"" + channel + "\")\nrecord " + className
                + "(String accountId) {}\n"));
    }

    void build() {
        this.compilation = ProcessorCompilation.compile(this.sources);
    }

    ProcessorCompilation compilation() {
        return this.compilation;
    }

    /**
     * @param aggregate an aggregate's name, such as {@code account}
     * @return the name of its class, such as {@code Account}
     */
    static String className(final String aggregate) {
        return aggregate.substring(0, 1).toUpperCase(Locale.ROOT) + aggregate.substring(1);
    }

    /**
     * @param domainType a domain type, such as {@code DECIMAL(12,2)}
     * @return a Java type that fits it
     */
    static String javaType(final String domainType) {
        return switch (domainType.replaceAll("\\(.*", "")) {
        case "DECIMAL" -> "java.math.BigDecimal";
        case "INTEGER" -> "long";
        case "BOOLEAN" -> "boolean";
        case "TIMESTAMP" -> "java.time.Instant";
        case "UUID" -> "java.util.UUID";
        default -> "String";
        };
    }
}
