package io.github.skyglass.ddc.gateway.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.database.spi.DatabaseProvider;

/**
 * Nothing outside a database provider depends on a specific database (ADR-56, ADR-151,
 * {@code constr~database-neutral-core~1}): not the gateway, not the provider SPI, and not the JDBC driver.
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

    // [utest -> dsn~pluggable-database-providers~1]
    @Test
    void checksTheProviderSpiAndTheJdbcDriver() {
        assertThat(PRODUCT.stream().map(JavaClass::getPackageName))
                .contains("io.github.skyglass.ddc.database.spi", "io.github.skyglass.ddc.jdbc",
                        "io.github.skyglass.ddc.gateway.intake.internal.adapter.plugin");
        assertThat(PRODUCT.contain(DatabaseProvider.class)).isTrue();
    }

    /** The driver stays small for the applications that load it: the JDK, Jackson, and the error codes, nothing else. */
    // [utest -> dsn~jdbc-driver-over-the-gateway-protocol~1]
    @Test
    void theJdbcDriverDependsOnlyOnTheJdkJacksonAndTheErrorCodes() {
        classes().that().resideInAPackage("io.github.skyglass.ddc.jdbc..").should().onlyDependOnClassesThat()
                .resideInAnyPackage("java..", "javax..", "tools.jackson..", "io.github.skyglass.ddc.jdbc..",
                        "io.github.skyglass.ddc.errors..")
                .check(PRODUCT);
    }
}
