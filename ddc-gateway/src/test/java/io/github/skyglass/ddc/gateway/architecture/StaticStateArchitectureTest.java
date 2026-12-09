package io.github.skyglass.ddc.gateway.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

/**
 * Production code keeps no static mutable state; state is an instance field of a bean (ADR-51).
 */
class StaticStateArchitectureTest {

    private static final JavaClasses PRODUCT = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .withImportOption(ProductionClasses.NO_TEST_SUPPORT)
            .withImportOption(ProductionClasses.NO_GENERATED_GRAMMAR)
            .importPackages("io.github.skyglass.ddc");

    // [utest -> dsn~no-static-mutable-state~1]
    @Test
    void noStaticFieldIsMutable() {
        noFields().that().areStatic().should().notBeFinal()
                .because("state, caches, and registries are instance fields of beans (ADR-51)")
                .allowEmptyShould(true)
                .check(PRODUCT);
    }
}
