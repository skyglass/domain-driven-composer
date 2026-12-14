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
import java.util.Set;
import java.util.stream.Collectors;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.github.skyglass.ddc.database.spi.SessionSearchPath;
import io.github.skyglass.ddc.database.spi.StatementAnalyzer;
import io.github.skyglass.ddc.database.spi.StructureCatalog.FunctionArity;
import io.github.skyglass.ddc.database.spi.StructureCatalog.RelationStructure;

/**
 * The rules of {@link IntakeValidationDomainService} ({@code dom~intake-validation-domain-service~1}), on domain
 * objects and without Spring; the PostgreSQL grammar turns each write into the names it uses.
 */
public class IntakeValidationDomainServiceDomainAcceptanceTest {
    private static final StatementAnalyzer GRAMMAR = ServiceLoader.load(StatementAnalyzer.class).stream()
            .map(ServiceLoader.Provider::get).filter(analyzer -> analyzer.name().equals("postgresql")).findFirst()
            .orElseThrow();
    private final Map<String, Set<String>> relations = new HashMap<>();
    private final Map<String, List<FunctionArity>> functions = new HashMap<>();
    private final Set<String> types = new HashSet<>();
    private final Set<String> unanswered = new HashSet<>();
    private SessionSearchPath searchPath = SessionSearchPath.of("public");
    private Optional<IntakeRefusal> refusal = Optional.empty();

    @Given("the catalog has relation {string} with the columns {string}")
    public void theCatalogHasRelation(final String relation, final String columns) {
        this.relations.put(relation, Arrays.stream(columns.split(",")).map(String::strip).collect(Collectors.toSet()));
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
            final Set<String> columns = IntakeValidationDomainServiceDomainAcceptanceTest.this.relations.get(key);
            return columns == null ? StructureLookup.missing()
                    : StructureLookup.found(new RelationStructure(schema, name, columns, Set.of()));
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
