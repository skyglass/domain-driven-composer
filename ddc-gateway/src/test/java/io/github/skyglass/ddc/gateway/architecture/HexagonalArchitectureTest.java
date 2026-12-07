package io.github.skyglass.ddc.gateway.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.stream.Stream;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import io.github.skyglass.ddc.ddd.ApplicationService;
import io.github.skyglass.fixtures.hexagonal.sample.ComponentInTheModuleApi;
import io.github.skyglass.fixtures.hexagonal.sample.application.AdapterInTheApplication;
import io.github.skyglass.fixtures.hexagonal.sample.application.port.PortClass;
import io.github.skyglass.fixtures.hexagonal.sample.application.service.ApplicationUsingAdapterUseCase;
import io.github.skyglass.fixtures.hexagonal.sample.application.service.IndirectHelper;
import io.github.skyglass.fixtures.hexagonal.sample.application.service.IndirectlyReachingUseCase;
import io.github.skyglass.fixtures.hexagonal.sample.application.service.UnmarkedUseCase;
import io.github.skyglass.fixtures.hexagonal.sample.domain.ComponentInDomain;
import io.github.skyglass.fixtures.hexagonal.sample.domain.DomainUsingJdbc;
import io.github.skyglass.fixtures.hexagonal.sample.internal.adapter.jdbc.JdbcAdapter;
import io.github.skyglass.fixtures.hexagonal.sample.internal.adapter.jdbc.TransactionalAdapter;
import io.github.skyglass.fixtures.hexagonal.sample.internal.adapter.jdbc.TransactionalAdapterClass;
import io.github.skyglass.fixtures.hexagonal.sample.internal.adapter.web.WebAdapterCallingJdbc;
import org.jmolecules.architecture.hexagonal.Adapter;
import org.jmolecules.architecture.hexagonal.Port;
import org.junit.jupiter.api.Test;

/**
 * The hexagonal layers of every application module (ADR-20, `design-domain-architecture`): {@code domain} at the
 * center, {@code application.service} and {@code application.port} around it, and {@code internal.adapter.<technology>}
 * outside. Each rule takes the modules' package, so it runs on the gateway's modules and on a fixture that breaks it.
 * The rules of aggregates, entities, and repositories follow with the first aggregate of the gateway
 * ({@code keep-the-gateways-configuration-as-events-in-a-configuration-database}).
 */
class HexagonalArchitectureTest {
    private static final String MODULES = "io.github.skyglass.ddc.gateway.*";
    private static final String FIXTURE = "io.github.skyglass.fixtures.hexagonal.*";
    private static final String[] TECHNOLOGY = { "java.sql..", "javax.sql..", "org.springframework.jdbc..",
        "org.springframework.web..", "org.springframework.http..", "jakarta.servlet..", "org.antlr.." };

    private static final DescribedPredicate<JavaClass> INFRASTRUCTURE = DescribedPredicate.describe(
            "infrastructure: an adapter, JDBC, the web, or ANTLR",
            javaClass -> javaClass.getPackageName().startsWith("io.github.skyglass.")
                    && (javaClass.getPackageName().contains(".internal.") || javaClass.getPackageName().endsWith(".internal"))
                    || Stream.of("java.sql", "javax.sql", "org.springframework.jdbc", "org.springframework.web",
                            "org.springframework.http", "jakarta.servlet", "org.antlr")
                            .anyMatch(javaClass.getPackageName()::startsWith));

    static List<ArchRule> rules(final String modules) {
        final String domain = modules + ".domain..";
        final String application = modules + ".application..";
        final String adapters = modules + ".internal.adapter..";
        return List.of(
                noClasses().that().resideInAPackage(domain).should().dependOnClassesThat()
                        .resideInAnyPackage(concat(TECHNOLOGY, application, modules + ".internal.."))
                        .because("ADR-20: the domain is the center of the hexagon and knows nothing outside it"),
                noClasses().that().resideInAPackage(application).should().dependOnClassesThat()
                        .resideInAnyPackage(concat(TECHNOLOGY, modules + ".internal.."))
                        .because("ADR-20: the application reaches adapters only through ports, and no technology"),
                noClasses().that().resideInAPackage(application).and().haveSimpleNameEndingWith("UseCase").should()
                        .transitivelyDependOnClassesThat(INFRASTRUCTURE)
                        .because("ADR-20: a use case and all it reaches leave the hexagon only through a port"),
                classes().that().areAnnotatedWith(Port.class).or().resideInAPackage(modules + ".application.port..")
                        .and().doNotHaveSimpleName("package-info").should().beInterfaces().andShould()
                        .beAnnotatedWith(Port.class).because("ADR-20: a port is an interface of the application"),
                classes().that().areMetaAnnotatedWith(Adapter.class).and().resideInAPackage(modules + "..")
                        .should().resideInAPackage(adapters)
                        .because("ADR-20: adapters live in internal.adapter.<technology>"),
                classes().that().resideInAPackage(modules + "..").and().haveSimpleNameEndingWith("UseCase").should()
                        .beAnnotatedWith(ApplicationService.class).andShould()
                        .resideInAPackage(modules + ".application.service..")
                        .because("ADR-20: a use case is the application service of one use case"),
                noMethods().that().areDeclaredInClassesThat().resideInAnyPackage(domain, adapters).should()
                        .beAnnotatedWith("org.springframework.transaction.annotation.Transactional")
                        .because("ADR-20, ADR-43: the application service is the transaction boundary"),
                noClasses().that().resideInAnyPackage(domain, adapters).should()
                        .beAnnotatedWith("org.springframework.transaction.annotation.Transactional")
                        .because("ADR-20, ADR-43: the application service is the transaction boundary"),
                slices().matching(modules.replace(".*", ".(*)") + ".internal.adapter.(*)..").should()
                        .notDependOnEachOther()
                        .because("ADR-20: one technology adapter never calls another; it goes through the application"),
                noClasses().that().resideInAPackage(domain).should()
                        .beMetaAnnotatedWith("org.springframework.stereotype.Component")
                        .because("ADR-20: Spring beans live in the application and adapter layers"),
                noClasses().that().resideInAPackage(modules).should()
                        .beMetaAnnotatedWith("org.springframework.stereotype.Component")
                        .because("ADR-20: a module's API is its published language, not an implementation"))
                .stream().map(rule -> rule.allowEmptyShould(true)).toList();
    }

    // [utest -> dsn~hexagonal-layers~1]
    @Test
    void everyModuleKeepsItsHexagonalLayers() {
        rules(MODULES).forEach(rule -> rule.check(ProductionClasses.ALL));
    }

    // [utest -> dsn~hexagonal-layers~1]
    @Test
    void everyRuleDetectsItsViolation() {
        final List<ArchRule> rules = rules(FIXTURE);
        final List<List<Class<?>>> violations = List.of(List.of(DomainUsingJdbc.class),
                List.of(ApplicationUsingAdapterUseCase.class, JdbcAdapter.class),
                List.of(IndirectlyReachingUseCase.class, IndirectHelper.class), List.of(PortClass.class),
                List.of(AdapterInTheApplication.class), List.of(UnmarkedUseCase.class),
                List.of(TransactionalAdapter.class), List.of(TransactionalAdapterClass.class),
                List.of(WebAdapterCallingJdbc.class, JdbcAdapter.class), List.of(ComponentInDomain.class),
                List.of(ComponentInTheModuleApi.class));
        for (int position = 0; position < rules.size(); position++) {
            final int index = position;
            final ArchRule rule = rules.get(index);
            final var classes = new ClassFileImporter().importClasses(violations.get(index));
            assertThatThrownBy(() -> rule.check(classes)).as("rule %d: %s", index, rule.getDescription()).isInstanceOf(AssertionError.class);
        }
    }

    private static String[] concat(final String[] first, final String... second) {
        return Stream.concat(Stream.of(first), Stream.of(second)).toArray(String[]::new);
    }
}
