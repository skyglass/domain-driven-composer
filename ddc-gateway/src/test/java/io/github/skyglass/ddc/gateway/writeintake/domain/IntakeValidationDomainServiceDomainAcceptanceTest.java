package io.github.skyglass.ddc.gateway.writeintake.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.OptionalInt;
import java.util.Set;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.github.skyglass.ddc.database.spi.DatabaseProvider;
import io.github.skyglass.ddc.database.spi.SessionSearchPath;
import io.github.skyglass.ddc.database.spi.StatementAnalyzer;
import io.github.skyglass.ddc.database.spi.StructureCatalog;
import io.github.skyglass.ddc.database.spi.StructureCatalog.ColumnType;
import io.github.skyglass.ddc.database.spi.StructureCatalog.FunctionArity;
import io.github.skyglass.ddc.database.spi.StructureCatalog.RelationStructure;
import io.github.skyglass.ddc.database.spi.StructureCatalog.TypeAssignments;
import io.github.skyglass.ddc.database.spi.StructureCatalog.TypeCategory;

/**
 * The rules of {@link IntakeValidationDomainService} ({@code dom~intake-validation-domain-service~1}), on domain
 * objects and without Spring; the PostgreSQL grammar turns each write into the names it uses.
 */
public class IntakeValidationDomainServiceDomainAcceptanceTest {
    private static final StatementAnalyzer GRAMMAR = ServiceLoader.load(StatementAnalyzer.class).stream()
            .map(ServiceLoader.Provider::get).filter(analyzer -> analyzer.name().equals("postgresql")).findFirst()
            .orElseThrow();
    private static final StructureCatalog LITERALS = ServiceLoader.load(DatabaseProvider.class).stream()
            .map(ServiceLoader.Provider::get).filter(provider -> provider.name().equals("postgresql")).findFirst()
            .flatMap(DatabaseProvider::structureCatalog).orElseThrow();
    private static final Map<String, ColumnType> TYPES = Map.of("integer", builtIn("int4", TypeCategory.NUMERIC),
            "numeric", builtIn("numeric", TypeCategory.NUMERIC), "text", builtIn("text", TypeCategory.STRING),
            "boolean", builtIn("bool", TypeCategory.BOOLEAN), "date", builtIn("date", TypeCategory.DATETIME),
            "uuid", builtIn("uuid", TypeCategory.OTHER), "jsonb", builtIn("jsonb", TypeCategory.OTHER));
    private final Map<String, Map<String, ColumnType>> relations = new HashMap<>();
    private final Set<TypeAssignments.Cast> casts = new HashSet<>();
    private final Set<String> numbers = new HashSet<>();
    private final Map<String, List<FunctionArity>> functions = new HashMap<>();
    private final Set<String> types = new HashSet<>();
    private final Set<String> unanswered = new HashSet<>();
    private SessionSearchPath searchPath = SessionSearchPath.of("public");
    private Optional<IntakeRefusal> refusal = Optional.empty();

    @Given("the catalog has relation {string} with the columns {string}")
    public void theCatalogHasRelation(final String relation, final String columns) {
        final Map<String, ColumnType> typed = new HashMap<>();
        for (final String column : columns.split(",")) {
            final String[] parts = column.strip().split(" ", 2);
            typed.put(parts[0], parts.length == 1 ? null : type(parts[1]));
        }
        this.relations.put(relation, typed);
    }

    @Given("the catalog converts the number types {string} to each other on assignment")
    public void theCatalogConvertsNumbers(final String types) {
        final List<String> names = Arrays.stream(types.split(",")).map(name -> "pg_catalog." + name.strip()).toList();
        this.numbers.addAll(names);
        names.forEach(source -> names.forEach(target -> this.casts.add(new TypeAssignments.Cast(source, target))));
    }

    @Given("the catalog converts {string} to {string} on assignment")
    public void theCatalogConverts(final String source, final String target) {
        this.casts.add(new TypeAssignments.Cast("pg_catalog." + source, "pg_catalog." + target));
    }

    private static ColumnType type(final String name) {
        if (name.startsWith("varchar(")) {
            return new ColumnType("pg_catalog", "varchar", TypeCategory.STRING, OptionalInt.of(Integer.parseInt(
                    name.substring("varchar(".length(), name.length() - 1))));
        }
        return java.util.Objects.requireNonNull(TYPES.get(name), name);
    }

    private static ColumnType builtIn(final String name, final TypeCategory category) {
        return new ColumnType("pg_catalog", name, category, OptionalInt.empty());
    }

    @Given("the catalog has function {string} taking {int} to {int} arguments")
    public void theCatalogHasFunctionWithDefaults(final String function, final int required, final int arguments) {
        this.functions.computeIfAbsent(function, ignored -> new ArrayList<>())
                .add(new FunctionArity(arguments, arguments - required, false));
    }

    @Given("the catalog has function {string} taking at least {int} argument(s)")
    public void theCatalogHasVariadicFunction(final String function, final int required) {
        this.functions.computeIfAbsent(function, ignored -> new ArrayList<>())
                .add(new FunctionArity(required, 0, true));
    }

    @Given("the catalog has type {string}")
    public void theCatalogHasType(final String type) {
        this.types.add(type);
    }

    @Given("the catalog cannot answer for relation {string}")
    public void theCatalogCannotAnswerFor(final String relation) {
        this.unanswered.add(relation);
    }

    @Given("the session's search path is {string}")
    public void theSessionsSearchPathIs(final String path) {
        final List<String> schemas = Arrays.stream(path.split(",")).map(String::strip).toList();
        this.searchPath = new SessionSearchPath(schemas.getFirst(), schemas);
    }

    // [at -> scn~domain-intake-validation-domain-service_refuses-a-relation-the-catalog-does-not-have~1]
    // [at -> scn~domain-intake-validation-domain-service_finds-an-unqualified-relation-on-the-search-path~1]
    // [at -> scn~domain-intake-validation-domain-service_passes-names-a-path-it-does-not-know-in-full-could-hide~1]
    // [at -> scn~domain-intake-validation-domain-service_refuses-a-column-its-relation-does-not-have~1]
    // [at -> scn~domain-intake-validation-domain-service_refuses-a-column-name-several-relations-have~1]
    // [at -> scn~domain-intake-validation-domain-service_passes-a-column-a-join-merges-or-a-qualifier-names~1]
    // [at -> scn~domain-intake-validation-domain-service_refuses-a-function-no-arity-matches~1]
    // [at -> scn~domain-intake-validation-domain-service_passes-a-call-with-defaults-variadic-or-a-type-conversion~1]
    // [at -> scn~domain-intake-validation-domain-service_passes-what-the-catalog-could-not-answer~1]
    // [at -> scn~domain-intake-validation-domain-service_passes-the-columns-of-a-scope-it-cannot-resolve~1]
    // [at -> scn~domain-intake-validation-domain-service_refuses-an-expression-its-column-cannot-take~1]
    // [at -> scn~domain-intake-validation-domain-service_passes-an-expression-its-column-takes-or-it-cannot-type~1]
    // [at -> scn~domain-intake-validation-domain-service_refuses-a-literal-its-column-cannot-read~1]
    // [at -> scn~domain-intake-validation-domain-service_passes-a-literal-its-column-may-read~1]
    @When("the write {string} is validated")
    public void theWriteIsValidated(final String write) {
        this.refusal = new IntakeValidationDomainService().check(
                GRAMMAR.analyze(write).references(), this.searchPath, new Catalog());
    }

    @Then("it is refused by the check {string} with SQLSTATE {string} naming {string}")
    public void itIsRefusedByTheCheck(final String check, final String sqlState, final String name) {
        assertThat(this.refusal).hasValueSatisfying(refused -> {
            assertThat(refused.check()).isEqualTo(check);
            assertThat(refused.sqlState()).isEqualTo(sqlState);
            assertThat(refused.name()).isEqualTo(name.contains(".") && !check.equals("unknown-table")
                    ? name.substring(name.lastIndexOf('.') + 1) : name);
            assertThat(refused.message()).startsWith("E-DDC-").contains(name);
        });
    }

    @Then("its message does not contain {string}")
    public void itsMessageDoesNotContain(final String value) {
        assertThat(this.refusal).hasValueSatisfying(refused -> assertThat(refused.message()).doesNotContain(value));
    }

    @Then("it passes")
    public void itPasses() {
        assertThat(this.refusal).isEmpty();
    }

    /** The catalog of the scenario's Background. */
    private final class Catalog implements StructureView {
        @Override
        public StructureLookup<RelationStructure> relation(final String schema, final String name) {
            final String key = schema + "." + name;
            if (IntakeValidationDomainServiceDomainAcceptanceTest.this.unanswered.contains(key)) {
                return StructureLookup.unknown();
            }
            final Map<String, ColumnType> columns = IntakeValidationDomainServiceDomainAcceptanceTest.this.relations
                    .get(key);
            if (columns == null) {
                return StructureLookup.missing();
            }
            final Map<String, ColumnType> typed = new HashMap<>();
            columns.forEach((column, type) -> {
                if (type != null) {
                    typed.put(column, type);
                }
            });
            return StructureLookup.found(new RelationStructure(schema, name, columns.keySet(), Set.of(), typed));
        }

        @Override
        public StructureLookup<TypeAssignments> assignments() {
            return StructureLookup.found(new TypeAssignments(IntakeValidationDomainServiceDomainAcceptanceTest.this.casts,
                    IntakeValidationDomainServiceDomainAcceptanceTest.this.numbers));
        }

        @Override
        public Optional<String> literalRefusal(final ColumnType column, final String literal) {
            return LITERALS.literalRefusal(column, literal);
        }

        @Override
        public StructureLookup<List<FunctionArity>> functions(final String schema, final String name) {
            final List<FunctionArity> arities = IntakeValidationDomainServiceDomainAcceptanceTest.this.functions
                    .get(schema + "." + name);
            return arities == null ? StructureLookup.missing() : StructureLookup.found(arities);
        }

        @Override
        public StructureLookup<Boolean> type(final String schema, final String name) {
            return IntakeValidationDomainServiceDomainAcceptanceTest.this.types.contains(schema + "." + name)
                    ? StructureLookup.found(Boolean.TRUE) : StructureLookup.missing();
        }
    }
}
