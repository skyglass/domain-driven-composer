package io.github.skyglass.ddc.gateway.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

/**
 * Nothing outside a database plugin depends on a specific database (ADR-56, {@code constr~database-neutral-core~1}).
 */
class DatabaseNeutralityArchitectureTest {

    private static final JavaClasses PRODUCT = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .withImportOption(ProductionClasses.NO_TEST_SUPPORT)
            .importPackages("io.github.skyglass.ddc");

    // [utest -> dsn~database-plugins-behind-spi~1]
    @Test
    void onlyThePluginDependsOnPostgresql() {
        noClasses().that().resideOutsideOfPackages("io.github.skyglass.ddc.database.postgresql..",
                        "io.github.skyglass.ddc.testsupport..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("org.postgresql..", "io.github.skyglass.ddc.database.postgresql..")
                .because("database-specific code belongs in a plugin behind the database SPI (ADR-56)")
                .check(PRODUCT);
    }
}
