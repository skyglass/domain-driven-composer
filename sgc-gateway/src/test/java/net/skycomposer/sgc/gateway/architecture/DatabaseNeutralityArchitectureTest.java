package net.skycomposer.sgc.gateway.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.database.spi.DatabaseProvider;

/**
 * Nothing outside a database provider depends on a specific database (ADR-56, ADR-151,
 * {@code constr~database-neutral-core~1}): not the gateway, not the provider SPI, and not the JDBC driver.
 */
class DatabaseNeutralityArchitectureTest {

    private static final JavaClasses PRODUCT = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .withImportOption(ProductionClasses.NO_TEST_SUPPORT)
            .importPackages("net.skycomposer.sgc");

    // [utest -> dsn~database-plugins-behind-spi~1]
    @Test
    void onlyThePluginDependsOnPostgresql() {
        noClasses().that().resideOutsideOfPackages("net.skycomposer.sgc.database.postgresql..",
                        "net.skycomposer.sgc.testsupport..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("org.postgresql..", "net.skycomposer.sgc.database.postgresql..")
                .because("database-specific code belongs in a plugin behind the database SPI (ADR-56)")
                .check(PRODUCT);
    }

    // [utest -> dsn~pluggable-database-providers~1]
    @Test
    void checksTheProviderSpiAndTheJdbcDriver() {
        assertThat(PRODUCT.stream().map(JavaClass::getPackageName))
                .contains("net.skycomposer.sgc.database.spi", "net.skycomposer.sgc.jdbc",
                        "net.skycomposer.sgc.gateway.intake.internal.adapter.plugin");
        assertThat(PRODUCT.contain(DatabaseProvider.class)).isTrue();
    }

    /** The driver stays small for the applications that load it: the JDK, Jackson, and the error codes, nothing else. */
    // [utest -> dsn~jdbc-driver-over-the-gateway-protocol~1]
    @Test
    void theJdbcDriverDependsOnlyOnTheJdkJacksonAndTheErrorCodes() {
        classes().that().resideInAPackage("net.skycomposer.sgc.jdbc..").should().onlyDependOnClassesThat()
                .resideInAnyPackage("java..", "javax..", "tools.jackson..", "net.skycomposer.sgc.jdbc..",
                        "net.skycomposer.sgc.errors..")
                .check(PRODUCT);
    }
}
