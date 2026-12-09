package io.github.skyglass.ddc.composer.bdd.composition.generatethetablesofanaggregate.aggregatetablegenerator;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import io.github.skyglass.ddc.composer.ProcessorCompilation;

/**
 * The state of an {@code aggregate-table-generator} scenario: the annotated aggregate the developer wrote, the database
 * plugin the build chooses, and the result of building them.
 */
final class AggregateTableGeneratorUseCaseFixture {
    private String aggregate = "account";
    private String source = source("account", "balance", "DECIMAL(12,2)");
    private Optional<String> database = Optional.empty();
    private ProcessorCompilation compilation;

    void aggregate(final String name, final String field, final String type) {
        this.aggregate = name;
        this.source = source(name, field, type);
    }

    void database(final String name) {
        this.database = Optional.of(name);
    }

    void build() {
        this.compilation = ProcessorCompilation.compile(Map.of(className(this.aggregate), this.source), this.database);
    }

    ProcessorCompilation compilation() {
        return this.compilation;
    }

    /**
     * @param name an aggregate's name
     * @return its migration, which must exist
     */
    String migration(final String name) {
        return this.compilation.migrations().entrySet().stream()
                .filter(migration -> migration.getKey().endsWith("__ddc_" + name + ".sql")).map(Map.Entry::getValue)
                .findFirst().orElseThrow(() -> new AssertionError("no migration of " + name + " in "
                        + this.compilation.migrations().keySet() + "; errors: " + this.compilation.errors()));
    }

    private static String source(final String name, final String field, final String type) {
        return """
                package fixture;

                import io.github.skyglass.ddc.model.*;

                @Aggregate("%s")
                class %s {
                    @AggregateId String id;
                    @Field(type = "%s") %s %s;
                }
                """.formatted(name, className(name), type, javaType(type), field);
    }

    private static String className(final String aggregate) {
        return aggregate.substring(0, 1).toUpperCase(Locale.ROOT) + aggregate.substring(1);
    }

    private static String javaType(final String domainType) {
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
