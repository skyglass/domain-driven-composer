package io.github.skyglass.ddc.gateway.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;

/** The code-checkable naming conventions of ADR-23. */
class NamingArchitectureTest {
    private static final JavaClasses FIXTURE = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.ONLY_INCLUDE_TESTS)
            .importPackages("io.github.skyglass.fixtures.naming");

    static final ArchRule NO_PREPOSITIONS = noClasses().that().areTopLevelClasses()
            // a whole camel-case word: "AccountWithOwner" breaks the rule, "SegmentFormat" does not
            .should().haveNameMatching(".*\\.[A-Za-z0-9]*(With|For|And|Of|At|To)([A-Z][A-Za-z0-9]*)?")
            .because("ADR-23: a preposition in a type name hides a missing view, parameter, or resource");

    static final ArchRule CONSTANTS = fields().that().areStatic().and().areFinal()
            .should().haveNameMatching("[A-Z][A-Z0-9_]*|serialVersionUID|\\$.*")
            .because("ADR-23: constants are in upper snake case");

    static final ArchRule TEST_CLASS_SUFFIXES = classes().that(declareTests()).and().areTopLevelClasses()
            .should().haveSimpleNameEndingWith("Test").orShould().haveSimpleNameEndingWith("IT")
            .because("ADR-23: unit tests end in Test, integration tests in IT; Surefire and Failsafe select them so");

    // [utest -> dsn~naming-conventions~1]
    @Test
    void typeNamesHaveNoPrepositions() {
        NO_PREPOSITIONS.check(ProductionClasses.ALL);
    }

    // [utest -> dsn~naming-conventions~1]
    @Test
    void constantsAreInUpperSnakeCase() {
        CONSTANTS.check(ProductionClasses.ALL);
    }

    // [utest -> dsn~naming-conventions~1]
    @Test
    void testClassesEndInTestOrIt() {
        TEST_CLASS_SUFFIXES.check(ProductionClasses.TESTS);
    }

    // [utest -> dsn~naming-conventions~1]
    @Test
    void detectsEveryViolationOfTheFixture() {
        assertThatThrownBy(() -> NO_PREPOSITIONS.check(FIXTURE)).hasMessageContaining("AccountWithOwner");
        assertThatThrownBy(() -> CONSTANTS.check(FIXTURE)).hasMessageContaining("maxRetries");
        assertThatThrownBy(() -> TEST_CLASS_SUFFIXES.check(FIXTURE)).hasMessageContaining("AccountChecks");
    }

    private static DescribedPredicate<JavaClass> declareTests() {
        return DescribedPredicate.describe("declare JUnit tests",
                type -> type.getMethods().stream().anyMatch(method -> method.isAnnotatedWith(Test.class)
                        || method.isAnnotatedWith(ParameterizedTest.class)));
    }
}
